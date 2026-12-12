/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.music.server

import android.content.Context
import android.net.Uri
import dev.asfakul.yumeiro.data.model.AudioTrack
import dev.asfakul.yumeiro.player.AudioQuality
import dev.asfakul.yumeiro.security.SecretBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * r50 item 41 (owner: lossless music streaming for IEMs / hi-fi): the user's own music server that speaks the
 * Subsonic API (Navidrome, Gonic, Airsonic, Ampache…). No Yumeiro server and no third-party proxy: the phone talks to
 * the user's server and asks for the ORIGINAL file (`format=raw`), so a FLAC / ALAC / WAV stays bit for bit.
 *
 * The Audio quality limit still applies: when the current tier is not lossless (e.g. "YouTube Music" on mobile data)
 * the server is asked to transcode down to that cap.
 *
 * Credentials never leave this object: the password is sealed with the Android Keystore ([SecretBox]); queue entries,
 * history and art keep only `yusub:<id>` / `yusub-art:<id>` and the signed URL is built when the player or image loader
 * needs it ([resolve]).
 */
object MusicServer {
    const val SCHEME = "yusub"
    const val ART_SCHEME = "yusub-art"
    private const val API = "1.16.1"
    private const val CLIENT = "Yumeiro"

    @Serializable
    data class Config(val url: String, val user: String, val secret: String, val name: String = "")

    data class Album(val id: String, val name: String, val artist: String, val cover: String?, val songs: Int, val year: Int?)

    /** One song; [suffix] / [contentType] / [bitRate] are what the server stores (before any transcoding). */
    data class Song(
        val id: String, val title: String, val artist: String, val album: String, val durationSec: Int,
        val cover: String?, val suffix: String?, val contentType: String?, val bitRate: Int?, val size: Long,
        val bitDepth: Int?, val sampleRate: Int?,
    ) {
        val lossless: Boolean get() = isLossless(suffix, contentType)
        /** "FLAC · 24-bit / 96 kHz", "MP3 · 320 kbps"… */
        val qualityLabel: String get() = label(suffix, bitRate, bitDepth, sampleRate)
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val _config = MutableStateFlow<Config?>(null)
    val config: StateFlow<Config?> = _config.asStateFlow()
    @Volatile private var loaded = false
    @Volatile private var plain: String? = null

    private fun file(context: Context) = File(context.applicationContext.filesDir, "music_server.json")

    fun load(context: Context): Config? {
        if (!loaded) synchronized(this) {
            if (!loaded) {
                _config.value = runCatching { json.decodeFromString(Config.serializer(), file(context).readText()) }.getOrNull()
                loaded = true
            }
        }
        return _config.value
    }

    /** Checks the server answers (ping with the credentials) and saves it. The error text is safe to show. */
    suspend fun connect(context: Context, url: String, user: String, password: String): Result<Config> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalise(url) ?: error("Enter the server address, like http://192.168.1.5:4533")
            require(user.isNotBlank()) { "Enter your user name" }
            val probe = Config(base, user.trim(), "")
            val r = call(context, probe, password, "ping")
            check(r != null) { "The server did not answer as a Subsonic server" }
            val sealed = SecretBox.seal(password) ?: error("Secure storage is unavailable on this device")
            val saved = probe.copy(secret = sealed, name = base.toHttpUrlOrNull()?.host.orEmpty())
            dev.asfakul.yumeiro.data.SafeJsonFile.write(file(context), json.encodeToString(Config.serializer(), saved))
            synchronized(this@MusicServer) { _config.value = saved; plain = password; loaded = true }
            saved
        }
    }

    fun disconnect(context: Context) = synchronized(this) {
        runCatching { file(context).delete() }
        _config.value = null; plain = null; loaded = true
    }

    suspend fun albums(context: Context, type: String = "newest", size: Int = 60, offset: Int = 0): List<Album> = withContext(Dispatchers.IO) {
        val c = load(context) ?: return@withContext emptyList()
        val r = call(context, c, password(c), "getAlbumList2", "type" to type, "size" to "$size", "offset" to "$offset") ?: return@withContext emptyList()
        r.obj("albumList2")?.arr("album").orEmpty().mapNotNull { album(it) }
    }

    suspend fun album(context: Context, id: String): List<Song> = withContext(Dispatchers.IO) {
        val c = load(context) ?: return@withContext emptyList()
        val r = call(context, c, password(c), "getAlbum", "id" to id) ?: return@withContext emptyList()
        r.obj("album")?.arr("song").orEmpty().mapNotNull { song(it) }
    }

    suspend fun search(context: Context, query: String): Pair<List<Album>, List<Song>> = withContext(Dispatchers.IO) {
        val c = load(context) ?: return@withContext emptyList<Album>() to emptyList()
        val r = call(context, c, password(c), "search3", "query" to query, "songCount" to "50", "albumCount" to "20", "artistCount" to "0")
            ?: return@withContext emptyList<Album>() to emptyList()
        val s = r.obj("searchResult3")
        s?.arr("album").orEmpty().mapNotNull { album(it) } to s?.arr("song").orEmpty().mapNotNull { song(it) }
    }

    /** A song as a player track. The URI is `yusub:<id>`; [resolve] signs it at play time. */
    fun track(s: Song): AudioTrack = AudioTrack(
        id = "$SCHEME:${s.id}", title = s.title, artist = s.artist, album = s.album, durationMs = s.durationSec * 1000L,
        uri = "$SCHEME:${s.id}", albumArtUri = s.cover?.let { "$ART_SCHEME:$it" }, sizeBytes = s.size, folderName = "Music server",
    )

    /** `yusub:<id>` → the signed stream URL (original file, or transcoded to the current tier's cap); other URIs as they are. */
    fun resolve(context: Context, uri: String): String {
        val c = load(context) ?: return uri
        return when {
            uri.startsWith("$SCHEME:") -> {
                val cap = AudioQuality.current().streamCapKbps
                val extra = streamParams(cap).toTypedArray()
                signed(c, password(c), "stream", "id" to uri.removePrefix("$SCHEME:"), *extra)
            }
            uri.startsWith("$ART_SCHEME:") -> signed(c, password(c), "getCoverArt", "id" to uri.removePrefix("$ART_SCHEME:"), "size" to "600")
            else -> uri
        }
    }

    /** Pure: original file when the tier has no cap; otherwise an MP3 at most [capKbps]. */
    fun streamParams(capKbps: Int): List<Pair<String, String>> =
        if (capKbps == Int.MAX_VALUE) listOf("format" to "raw") else listOf("maxBitRate" to "$capKbps", "format" to "mp3")

    fun isLossless(suffix: String?, contentType: String?): Boolean {
        val s = suffix?.lowercase()
        val t = contentType?.lowercase()
        return s in LOSSLESS_SUFFIX || (t != null && LOSSLESS_TYPES.any { t.contains(it) })
    }

    fun label(suffix: String?, bitRate: Int?, bitDepth: Int?, sampleRate: Int?): String {
        val fmt = suffix?.uppercase()?.takeIf { it.isNotBlank() } ?: return ""
        val lossless = isLossless(suffix, null)
        val detail = when {
            lossless && bitDepth != null && bitDepth > 0 && sampleRate != null && sampleRate > 0 -> "$bitDepth-bit / ${khz(sampleRate)}"
            lossless && sampleRate != null && sampleRate > 0 -> khz(sampleRate)
            bitRate != null && bitRate > 0 -> "$bitRate kbps"
            else -> null
        }
        return listOfNotNull(fmt, detail).joinToString(" · ")
    }

    private fun khz(hz: Int): String { val k = hz / 1000.0; return if (k == Math.floor(k)) "${k.toInt()} kHz" else "%.1f kHz".format(java.util.Locale.US, k) }

    /** "192.168.1.5:4533" → "http://192.168.1.5:4533"; trailing slash and "/rest" removed. Null when it is not a URL. */
    fun normalise(url: String): String? {
        val t = url.trim().removeSuffix("/").removeSuffix("/rest").removeSuffix("/")
        if (t.isBlank()) return null
        val withScheme = if (t.startsWith("http://", true) || t.startsWith("https://", true)) t else "http://$t"
        return withScheme.toHttpUrlOrNull()?.let { withScheme }
    }

    /** Subsonic token auth: t = md5(password + salt). Pure, unit-tested. */
    fun token(password: String, salt: String): String =
        MessageDigest.getInstance("MD5").digest((password + salt).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun password(c: Config): String = plain ?: (SecretBox.open(c.secret).orEmpty().also { plain = it })

    private fun salt(): String { val b = ByteArray(8); SecureRandom().nextBytes(b); return b.joinToString("") { "%02x".format(it) } }

    private fun signed(c: Config, password: String, method: String, vararg q: Pair<String, String>): String {
        val salt = salt()
        val b = "${c.url}/rest/$method.view".toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("u", c.user).addQueryParameter("t", token(password, salt)).addQueryParameter("s", salt)
            .addQueryParameter("v", API).addQueryParameter("c", CLIENT).addQueryParameter("f", "json")
        q.forEach { (k, v) -> b.addQueryParameter(k, v) }
        return b.build().toString()
    }

    /** The "subsonic-response" object when status is ok; null otherwise. Never logs the URL (it carries the token). */
    private fun call(context: Context, c: Config, password: String, method: String, vararg q: Pair<String, String>): JsonObject? {
        val req = Request.Builder().url(signed(c, password, method, *q)).build()
        val body = dev.asfakul.yumeiro.network.NetworkClient.get(context).newCall(req).execute().use { r ->
            if (!r.isSuccessful) error(if (r.code == 401 || r.code == 403) "Wrong user name or password" else "The server answered ${r.code}")
            r.body?.string().orEmpty()
        }
        val root = runCatching { json.parseToJsonElement(body).jsonObject["subsonic-response"]?.jsonObject }.getOrNull() ?: return null
        if (root.str("status") != "ok") {
            val err = root.obj("error")
            val code = err?.get("code")?.jsonPrimitive?.contentOrNull
            error(if (code == "40" || code == "41") "Wrong user name or password" else err?.str("message") ?: "The server refused the request")
        }
        return root
    }

    private fun album(e: JsonElement): Album? = runCatching {
        val o = e.jsonObject
        Album(o.str("id") ?: return null, o.str("name") ?: o.str("title").orEmpty(), o.str("artist").orEmpty(), o.str("coverArt"),
            o.str("songCount")?.toIntOrNull() ?: 0, o.str("year")?.toIntOrNull())
    }.getOrNull()

    internal fun song(e: JsonElement): Song? = runCatching {
        val o = e.jsonObject
        Song(o.str("id") ?: return null, o.str("title").orEmpty(), o.str("artist").orEmpty(), o.str("album").orEmpty(),
            o.str("duration")?.toIntOrNull() ?: 0, o.str("coverArt"), o.str("suffix"), o.str("contentType"),
            o.str("bitRate")?.toIntOrNull(), o.str("size")?.toLongOrNull() ?: 0L,
            o.str("bitDepth")?.toIntOrNull(), o.str("samplingRate")?.toIntOrNull())
    }.getOrNull()

    private fun JsonObject.str(k: String): String? = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    private fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject?.arr(k: String): JsonArray? = (this?.get(k) as? JsonArray)

    private val LOSSLESS_SUFFIX = setOf("flac", "alac", "wav", "aiff", "aif", "ape", "wv", "dsf", "dff")
    private val LOSSLESS_TYPES = listOf("flac", "x-wav", "audio/wav", "aiff", "x-ape", "wavpack")

    /** Coil: `yusub-art:<id>` (a String model, before Coil's own String → Uri step) → the signed cover URL. */
    class ArtMapper(private val context: Context) : coil.map.Mapper<String, Uri> {
        override fun map(data: String, options: coil.request.Options): Uri? =
            if (data.startsWith("$ART_SCHEME:")) Uri.parse(resolve(context, data)) else null
    }
}
