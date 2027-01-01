/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.watch

import dev.asfakul.yumeiro.l10n.tr
import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.Player
import dev.asfakul.yumeiro.network.NetworkClient
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Watch together.
 *  - Same Wi-Fi, with no server: one phone hosts a tiny HTTP endpoint on the local network (advertised with Android
 *    NSD / mDNS); the others poll its state and send their own changes back (POST /action).
 *  - r48 item 41, over the internet: a room on Yumeiro's free Cloudflare Worker (server/src/watch.ts, a Durable Object
 *    relaying WebSocket messages; 6-character code, up to 8 people, no account, nothing kept after it empties).
 * Everyone in a room can play, pause, seek and change the episode; the newest change (room seq) wins. A phone's own
 * player is only reported when it differs from the room ([isOwnChange]), so applying a room change never echoes back.
 * Each device streams from the source itself, so no video is relayed.
 *
 * Restructure P2-16: moved from :app unchanged in the same package. What this phone plays, opening the room's title,
 * the error message and the room server's host are the app's; they are the hooks below, set by MTApplication.
 */
object WatchTogether {
    private const val TAG = "WatchTogether"

    /** What this phone's online player shows now (the app's player session), or null. */
    data class Now(val api: String, val url: String, val version: String, val index: Int, val title: String)

    /** How [openTitle] ended. */
    enum class Open { NO_SOURCE, FAILED, OPENED }

    /** Hook (MTApplication): the app's online player state, read once per use. Unset: nothing is playing. */
    @Volatile var nowPlaying: () -> Now? = { null }

    /**
     * Hook (MTApplication): opens the room's title. The app finds the room's extension (none: [Open.NO_SOURCE], before
     * `onFound`), calls `onFound`, loads the title page (fails: [Open.FAILED]), then reads `targetAt` and plays on the
     * main thread ([Open.OPENED]). Unset: [Open.NO_SOURCE].
     */
    @Volatile var openTitle: suspend (context: Context, room: RoomState, onFound: () -> Unit, targetAt: () -> Long) -> Open =
        { _, _, _, _ -> Open.NO_SOURCE }

    /** Hook (MTApplication): a visible error message. Unset: nothing is shown. */
    @Volatile var showError: (Context, String) -> Unit = { _, _ -> }

    /** Hook (MTApplication): the room server's host (the app's CLOUD_HOST). Unset: empty, so no online room opens. */
    @Volatile var cloudHost: String = ""
    const val SERVICE_TYPE = "_yumeiro-room._tcp."

    enum class Role { NONE, HOST, GUEST, ONLINE }

    /** Positions closer than this count as "together" (no seek, no report). */
    const val DRIFT_MS = 2_500L

    data class RoomState(
        val api: String = "",
        val url: String = "",
        val version: String = "",
        val index: Int = -1,
        val title: String = "",
        val positionMs: Long = 0,
        val playing: Boolean = false,
        /** Host clock when [positionMs] was sampled. */
        val at: Long = 0,
        val seq: Long = 0,
    ) {
        /** Same title and episode (version is not compared: one person on dub does not move the others). */
        fun sameContent(o: RoomState) = api == o.api && url == o.url && index == o.index
        val hasContent: Boolean get() = api.isNotBlank() && url.isNotBlank()

        fun toJson(): JSONObject = JSONObject().put("api", api).put("url", url).put("version", version).put("index", index)
            .put("title", title).put("positionMs", positionMs).put("playing", playing).put("at", at).put("seq", seq)

        /** Position "now" on the host clock, extrapolated while playing. */
        fun positionAt(hostNow: Long): Long = if (playing) positionMs + (hostNow - at).coerceAtLeast(0) else positionMs

        companion object {
            fun from(o: JSONObject) = RoomState(o.optString("api"), o.optString("url"), o.optString("version"), o.optInt("index", -1),
                o.optString("title"), o.optLong("positionMs"), o.optBoolean("playing"), o.optLong("at"), o.optLong("seq"))
        }
    }

    data class Status(
        val role: Role = Role.NONE,
        val roomName: String = "",
        val code: String = "",
        val address: String = "",
        val guests: Int = 0,
        val connected: Boolean = false,
        val message: String? = null,
        val state: RoomState = RoomState(),
        /** ONLINE: everyone in the room (this phone included). */
        val people: List<String> = emptyList(),
    )

    data class Found(val name: String, val host: String, val port: Int)

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()
    private val _found = MutableStateFlow<List<Found>>(emptyList())
    val found: StateFlow<List<Found>> = _found.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private var server: RoomServer? = null
    private var registration: NsdManager.RegistrationListener? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private var guestJob: Job? = null
    private var multicast: WifiManager.MulticastLock? = null
    @Volatile private var player: Player? = null
    @Volatile private var hostState = RoomState()
    private val seen = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** The room's newest state this phone knows (guest / online), on the room's clock. */
    @Volatile private var room = RoomState()
    /** Room clock minus this phone's clock. */
    @Volatile private var roomOffset = 0L
    /** While this phone opens the room's episode: the content it is leaving and the one it is opening. */
    @Volatile private var leaving: RoomState? = null
    @Volatile private var opening: RoomState? = null
    private val applyLock = Mutex()
    private var socket: WebSocket? = null
    @Volatile private var appContext: Context? = null
    /** Guest / online: the room's state has arrived at least once (before that, this phone's player is not reported). */
    @Volatile private var synced = false

    /**
     * Pure rule: [local] (this phone's player now) is a person's own action, not the room's echo, when it shows other
     * content, the other play/pause, or a position more than [DRIFT_MS] from the room's. While the room's episode is
     * still opening, the episode being left is not a change; anything else (a third one) is.
     */
    internal fun isOwnChange(local: RoomState, room: RoomState, roomNow: Long, leaving: RoomState? = null): Boolean {
        if (!local.hasContent) return false
        if (!room.hasContent) return true
        if (!local.sameContent(room)) return leaving == null || !local.sameContent(leaving)
        if (local.playing != room.playing) return true
        return abs(local.positionMs - room.positionAt(roomNow)) > DRIFT_MS
    }

    /** Pure rule: a received state replaces the known one only when it is newer (the room's seq), or the room restarted. */
    internal fun isNewer(remote: RoomState, known: RoomState): Boolean = remote.seq > known.seq || (remote.seq == 1L && known.seq > 1L)

    /** This phone's player as a room state (on this phone's clock). playWhenReady, not isPlaying: buffering is not a pause. */
    private fun localState(): RoomState {
        val s = nowPlaying()
        val p = player
        return RoomState(
            api = s?.api.orEmpty(), url = s?.url.orEmpty(), version = s?.version.orEmpty(), index = s?.index ?: -1,
            title = s?.title.orEmpty(), positionMs = p?.currentPosition ?: 0, playing = p?.playWhenReady == true,
            at = System.currentTimeMillis(),
        )
    }

    // region host

    fun host(context: Context, name: String) {
        leave(context)
        val app = context.applicationContext
        appContext = app
        val code = (1000 + SecureRandom().nextInt(9000)).toString()
        val srv = RoomServer(code).also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true) }
        server = srv
        val ip = localIp() ?: "?"
        _status.value = Status(Role.HOST, name.ifBlank { tr(R.string.yumeiro_room, "Yumeiro room") }, code, "$ip:${srv.listeningPort}", state = hostState)
        val info = NsdServiceInfo().apply { serviceName = name.ifBlank { tr(R.string.yumeiro_room, "Yumeiro room") }; serviceType = SERVICE_TYPE; port = srv.listeningPort }
        val nsd = app.getSystemService(NsdManager::class.java)
        val reg = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { _status.value = _status.value.copy(roomName = info.serviceName) }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) { Log.w(TAG, "register $errorCode") }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registration = reg
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg) }.onFailure { Log.w(TAG, "nsd", it) }
        publishFromPlayer()
        // N1-2: a video already playing (floating window) was bound before the room existed; follow it now.
        attachIfActive()
    }

    private fun publishFromPlayer() {
        if (_status.value.role != Role.HOST) return
        if (opening != null) { settleOpening(); if (opening != null) return }
        val s = nowPlaying()
        val p = player
        val next = RoomState(
            api = s?.api.orEmpty(), url = s?.url.orEmpty(), version = s?.version.orEmpty(), index = s?.index ?: -1,
            title = s?.title.orEmpty(), positionMs = p?.currentPosition ?: 0, playing = p?.playWhenReady == true,
            at = System.currentTimeMillis(), seq = hostState.seq + 1,
        )
        hostState = next
        _status.value = _status.value.copy(state = next, guests = seen.count { System.currentTimeMillis() - it.value < 5_000 })
    }

    private class RoomServer(val code: String) : NanoHTTPD(0) {
        override fun serve(session: IHTTPSession): Response {
            if (session.headers["x-room-code"] != code) return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "wrong code")
            return when (session.uri) {
                "/state" -> {
                    session.headers["x-guest"]?.let { seen[it.take(40)] = System.currentTimeMillis() }
                    val body = hostState.toJson().put("now", System.currentTimeMillis()).toString()
                    newFixedLengthResponse(Response.Status.OK, "application/json", body)
                }
                // r48 item 41: a guest played, paused, seeked or changed the episode. The host takes it as the room's
                // newest state (its own clock and seq) and its player follows; every guest sees it on the next poll.
                "/action" -> {
                    if (session.method != Method.POST) return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, "text/plain", "")
                    val len = session.headers["content-length"]?.toIntOrNull() ?: 0
                    if (len <= 0 || len > 8_192) return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "")
                    val raw = runCatching { val b = ByteArray(len); var r = 0; while (r < len) { val n = session.inputStream.read(b, r, len - r); if (n < 0) break; r += n }; JSONObject(String(b, 0, r)) }.getOrNull()
                        ?: return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "")
                    val g = RoomState.from(raw)
                    if (!g.hasContent) return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "")
                    val now = System.currentTimeMillis()
                    val next = g.copy(title = g.title.take(200), at = now, seq = hostState.seq + 1)
                    hostState = next
                    _status.value = _status.value.copy(state = next)
                    appContext?.let { app -> scope.launch { applyLock.withLock { follow(app, next, 0L) } } }
                    newFixedLengthResponse(Response.Status.OK, "application/json", next.toJson().put("now", now).toString())
                }
                else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "")
            }
        }
    }

    // endregion

    // region guest

    fun discover(context: Context) {
        stopDiscovery(context)
        val app = context.applicationContext
        val nsd = app.getSystemService(NsdManager::class.java)
        _found.value = emptyList()
        multicast = (app.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("yumeiro-room").apply { setReferenceCounted(false); acquire() }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { Log.w(TAG, "discover $errorCode") }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) { _found.value = _found.value.filterNot { it.name == info.serviceName } }
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                runCatching {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host?.hostAddress ?: return
                            _found.value = (_found.value.filterNot { it.name == info.serviceName } + Found(info.serviceName, host, info.port))
                        }
                    })
                }
            }
        }
        discovery = listener
        runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { Log.w(TAG, "discover", it) }
    }

    fun stopDiscovery(context: Context) {
        discovery?.let { d -> runCatching { context.applicationContext.getSystemService(NsdManager::class.java).stopServiceDiscovery(d) } }
        discovery = null
        runCatching { multicast?.release() }
        multicast = null
    }

    /** Joins `host:port` with the 4-digit code the host shows. */
    fun join(context: Context, address: String, code: String, name: String = address) {
        leave(context)
        val app = context.applicationContext
        appContext = app
        val base = "http://" + address.removePrefix("http://").trim().removeSuffix("/")
        guestBase = base; guestCode = code.trim()
        val guestId = java.util.UUID.randomUUID().toString()
        _status.value = Status(Role.GUEST, name, code, address, message = tr(R.string.watch_connecting, "Connecting…"))
        val client = NetworkClient.get(app).newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
        attachIfActive()
        guestJob = scope.launch {
            var failures = 0
            while (isActive) {
                val t0 = System.currentTimeMillis()
                val result = runCatching {
                    client.newCall(Request.Builder().url("$base/state").header("x-room-code", code.trim()).header("x-guest", guestId).build()).execute().use { r ->
                        if (r.code == 403) error("Wrong room code")
                        if (!r.isSuccessful) error("Room answered HTTP ${r.code}")
                        JSONObject(r.body.string())
                    }
                }
                val t1 = System.currentTimeMillis()
                result.onSuccess { o ->
                    failures = 0
                    val remote = RoomState.from(o)
                    // Host clock offset estimated from the round trip midpoint.
                    roomOffset = o.optLong("now") - (t0 + t1) / 2
                    _status.value = _status.value.copy(connected = true, message = null, state = remote)
                    received(app, remote)
                }.onFailure { e ->
                    failures++
                    _status.value = _status.value.copy(connected = false, message = e.message ?: tr(R.string.cant_reach_the_room, "Can't reach the room"))
                    if (e.message == "Wrong room code") {
                        // N1-1: leave() resets the status, so the guest card (and its message) vanished silently.
                        leave(app)
                        showError(app, "Wrong room code. Check the 4-digit code on the host's screen")
                        return@launch
                    }
                    if (failures > 30) { _status.value = _status.value.copy(message = tr(R.string.the_room_closed, "The room closed")); return@launch }
                }
                delay(1_000)
            }
        }
    }

    @Volatile private var guestBase = ""
    @Volatile private var guestCode = ""

    /** A state from the room (guest poll, online message): newer ones are followed, in order. */
    private suspend fun received(context: Context, remote: RoomState) {
        applyLock.withLock {
            synced = true
            if (!isNewer(remote, room)) {
                // Same or older seq (a poll, a reply that crossed this phone's own change): only keep in step.
                follow(context, room, roomOffset, positionOnly = true); return
            }
            room = remote
            follow(context, remote, roomOffset)
        }
    }

    /** Opens the room's title / episode when this phone shows something else, then matches play/pause and position. */
    private suspend fun follow(context: Context, remote: RoomState, offset: Long, positionOnly: Boolean = false) {
        if (!remote.hasContent) return
        val cur = nowPlaying()
        val local = RoomState(api = cur?.api.orEmpty(), url = cur?.url.orEmpty(), index = cur?.index ?: -1)
        if (!local.sameContent(remote)) {
            if (positionOnly) return
            if (opening?.sameContent(remote) == true) return // already opening
            when (openTitle(context, remote, { leaving = local; opening = remote }, { remote.positionAt(System.currentTimeMillis() + offset) })) {
                Open.NO_SOURCE -> _status.value = _status.value.copy(message = tr(R.string.install_to_follow_room, "Install \"%1\$s\" to follow this room", remote.api))
                Open.FAILED -> {
                    leaving = null; opening = null
                    _status.value = _status.value.copy(message = tr(R.string.couldnt_open_title, "Couldn't open %1\$s", remote.title))
                }
                Open.OPENED -> Unit
            }
            return
        }
        settleOpening()
        val p = player ?: return
        withContext(Dispatchers.Main) {
            val target = remote.positionAt(System.currentTimeMillis() + offset)
            if (abs(p.currentPosition - target) > DRIFT_MS) p.seekTo(target)
            if (p.playWhenReady != remote.playing) p.playWhenReady = remote.playing
        }
    }

    /** The room's episode is on screen now: changes are this person's again. */
    private fun settleOpening() {
        val o = opening ?: return
        val cur = nowPlaying() ?: return
        if (cur.api == o.api && cur.url == o.url && cur.index == o.index) { opening = null; leaving = null }
    }

    /** This person played, paused, seeked or changed the episode: tell the room (unless it is the room's own echo). */
    private fun onLocalChange() {
        val role = _status.value.role
        if (role == Role.NONE) return
        if (role == Role.HOST) { publishFromPlayer(); return }
        if (!synced) return
        settleOpening()
        val local = localState()
        val known = room
        if (!isOwnChange(local, known, System.currentTimeMillis() + roomOffset, leaving)) return
        // Optimistic: the room now looks like this phone (its clock), so the next events compare against it.
        room = local.copy(at = System.currentTimeMillis() + roomOffset, seq = known.seq)
        leaving = null; opening = null
        when (role) {
            Role.ONLINE -> socket?.send(JSONObject().put("t", "state").put("s", local.toJson()).toString())
            Role.GUEST -> {
                val app = appContext ?: return
                val base = guestBase; val code = guestCode
                scope.launch {
                    runCatching {
                        val client = NetworkClient.get(app).newBuilder().callTimeout(4, TimeUnit.SECONDS).build()
                        val body = local.toJson().toString().toRequestBody("application/json".toMediaType())
                        client.newCall(Request.Builder().url("$base/action").header("x-room-code", code).post(body).build()).execute().use { r ->
                            if (r.isSuccessful) { val s = RoomState.from(JSONObject(r.body.string())); applyLock.withLock { if (isNewer(s, room)) room = s } }
                        }
                    }.onFailure { Log.w(TAG, "action", it) }
                }
            }
            else -> Unit
        }
    }

    // endregion

    // region online (r48 item 41)

    private val cloudBase: String get() = "https://" + cloudHost

    /** Starts a room on Yumeiro's server and joins it; the 6-character code is shown to share. */
    fun startOnline(context: Context, name: String) {
        leave(context)
        val app = context.applicationContext
        appContext = app
        _status.value = Status(Role.ONLINE, roomName = name, message = tr(R.string.watch_connecting, "Connecting…"))
        scope.launch {
            val code = runCatching {
                NetworkClient.get(app).newCall(Request.Builder().url("$cloudBase/v1/watch/new").post(ByteArray(0).toRequestBody(null)).build()).execute().use { r ->
                    if (!r.isSuccessful) error("HTTP ${r.code}")
                    JSONObject(r.body.string()).getString("code")
                }
            }.getOrElse {
                _status.value = Status(message = tr(R.string.cant_reach_the_room, "Can't reach the room"))
                showError(app, tr(R.string.couldnt_start_room, "Couldn't start a room. Check the connection and try again."))
                return@launch
            }
            withContext(Dispatchers.Main) { connect(app, code, name, create = true) }
        }
    }

    /** Joins an internet room with its 6-character code. */
    fun joinOnline(context: Context, code: String, name: String) {
        leave(context)
        val app = context.applicationContext
        appContext = app
        connect(app, normalizeCode(code), name, create = false)
    }

    /** Codes are typed loosely: spaces, dashes and lower case are fine. */
    fun normalizeCode(c: String) = c.uppercase().filter { it in ROOM_ALPHABET }
    const val ROOM_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val ROOM_CODE_LENGTH = 6

    private var me = ""

    private fun connect(app: Context, code: String, name: String, create: Boolean, attempt: Int = 0) {
        me = java.util.UUID.randomUUID().toString().take(12)
        _status.value = _status.value.copy(role = Role.ONLINE, roomName = name, code = code, address = cloudHost,
            connected = false, message = tr(R.string.watch_connecting, "Connecting…"))
        attachIfActive()
        val client = NetworkClient.get(app).newBuilder().pingInterval(25, TimeUnit.SECONDS).build()
        val url = "$cloudBase/v1/watch/$code?id=$me&name=" + java.net.URLEncoder.encode(name.take(32), "UTF-8") + if (create) "&create=1" else ""
        val mine = Any()
        socketOwner = mine
        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                if (socketOwner !== mine) return
                _status.value = _status.value.copy(connected = true, message = null)
                webSocket.send(JSONObject().put("t", "ping").put("c", System.currentTimeMillis()).toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (socketOwner !== mine) return
                val o = runCatching { JSONObject(text) }.getOrNull() ?: return
                val localNow = System.currentTimeMillis()
                when (o.optString("t")) {
                    "welcome", "state" -> {
                        if (o.has("now")) roomOffset = o.optLong("now") - localNow
                        o.optJSONArray("people")?.let { setPeople(it) }
                        val s = o.optJSONObject("s")?.let { RoomState.from(it) } ?: return
                        _status.value = _status.value.copy(state = s)
                        if (o.optString("t") == "welcome" && !s.hasContent) {
                            // A new room: what this phone already plays becomes the room's.
                            room = RoomState(); synced = true; main.post { onLocalChange() }
                        } else scope.launch { received(app, s) }
                    }
                    "people" -> o.optJSONArray("people")?.let { setPeople(it) }
                    // Clock offset from the round trip midpoint.
                    "pong" -> { val c = o.optLong("c"); if (c > 0) roomOffset = o.optLong("now") - (c + localNow) / 2 }
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                if (socketOwner !== mine) return
                val code0 = response?.code
                when {
                    code0 == 409 && create && attempt < 3 -> main.post { startOnline(app, name) }
                    code0 == 404 -> { leave(app); showError(app, tr(R.string.no_room_with_code, "No room with that code. Check the code, or ask for a new one.")) }
                    code0 == 429 -> { leave(app); showError(app, tr(R.string.room_full_or_busy, "That room is full (8 people) or busy. Try again in a minute.")) }
                    attempt < 5 && _status.value.role == Role.ONLINE -> {
                        _status.value = _status.value.copy(connected = false, message = tr(R.string.cant_reach_the_room, "Can't reach the room"))
                        main.postDelayed({ if (socketOwner === mine) connect(app, code, name, create = false, attempt = attempt + 1) }, 2_000L * (attempt + 1))
                    }
                    else -> _status.value = _status.value.copy(connected = false, message = tr(R.string.the_room_closed, "The room closed"))
                }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (socketOwner !== mine) return
                _status.value = _status.value.copy(connected = false, message = tr(R.string.the_room_closed, "The room closed"))
            }
        })
    }
    @Volatile private var socketOwner: Any? = null

    private fun setPeople(a: org.json.JSONArray) {
        val names = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { if (it.optString("id") == me) tr(R.string.you_name, "%1\$s (you)", it.optString("name")) else it.optString("name") }
        _status.value = _status.value.copy(people = names, guests = (names.size - 1).coerceAtLeast(0))
    }

    // endregion

    /** Called by the video player while it is on screen. */
    private var bound: Pair<Player, Player.Listener>? = null

    fun bind(p: Player?) {
        // R15: the player is reused for the next video (PlaybackSession), so the previous listener
        // must go, or every video added one more publisher to the same player.
        detach()
        player = p
        attachIfActive()
    }

    private fun detach() { bound?.let { (old, l) -> old.removeListener(l) }; bound = null }

    /** Main thread. Listens to the bound player while this phone is in a room (once per player). */
    private fun attachIfActive() {
        val p = player ?: return
        if (_status.value.role == Role.NONE || bound?.first === p) return
        detach()
        p.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (player === p) onLocalChange() }
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (player === p && _status.value.role == Role.HOST) publishFromPlayer() }
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (player === p && (reason == Player.DISCONTINUITY_REASON_SEEK || _status.value.role == Role.HOST)) onLocalChange()
            }
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) { if (player === p) onLocalChange() }
        }.also { bound = p to it })
        tick()
    }

    private var ticking = false
    private fun tick() {
        if (ticking) return
        ticking = true
        main.post(object : Runnable {
            override fun run() {
                when (_status.value.role) {
                    Role.NONE -> { ticking = false; return }
                    Role.HOST -> publishFromPlayer()
                    // An episode picked from the list (no player event yet) or the room's episode now open.
                    else -> { settleOpening(); val l = localState(); if (l.hasContent && !l.sameContent(room)) onLocalChange() }
                }
                main.postDelayed(this, 3_000)
            }
        })
    }

    fun leave(context: Context) {
        guestJob?.cancel(); guestJob = null
        socketOwner = null
        socket?.let { runCatching { it.close(1000, "bye") } }; socket = null
        room = RoomState(); roomOffset = 0; leaving = null; opening = null; synced = false
        detach()
        server?.let { runCatching { it.stop() } }; server = null
        registration?.let { r -> runCatching { context.applicationContext.getSystemService(NsdManager::class.java).unregisterService(r) } }
        registration = null
        seen.clear()
        hostState = RoomState()
        _status.value = Status()
    }

    private fun localIp(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()
}
