/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.novel

import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.sources.js.QuickJsGuard
import android.content.Context
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsInterruptedException
import com.dokar.quickjs.binding.FunctionBinding
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * NOVEL-1 (owner item 26): one QuickJS context running one LNReader novel plugin (CommonJS), unmodified, on top of
 * the cheerio bundle + require() harness Zangetsu uses (assets/js/lnreader_*.js). Requests go through Kotlin
 * ([fetch]: OkHttp with Yumeiro's DNS, proxy and browser-check passes). One engine per plugin, so a slow or broken
 * source never holds up another; calls on one engine are serialised and stopped after [CALL_TIMEOUT_MS].
 */
class NovelEngine(
    private val context: Context,
    val plugin: NovelPlugin,
    private val code: String,
    private val client: OkHttpClient,
    /**
     * BUG-021: the source's engine now, asked by a call that finds this one closed (the plugin was updated, rolled
     * back or removed, or the cache let it go). Null answers "not installed any more"; tests pass none.
     */
    private val reopen: (() -> NovelEngine?)? = null,
) {
    private val mutex = Mutex()
    private var js: QuickJs? = null
    /** BUG-021: set by [close]; a closed engine never makes a runtime again (one made then was in no map: a leak). */
    @Volatile private var closed = false
    /** r55 SEC (SRC-2 sweep): a plugin's requests never reach the user's own network (router, NAS, loopback servers). */
    // r56 SEC3: and, like script sources, a plugin never sends or receives cookies of the Google / YouTube session.
    private val guarded: OkHttpClient by lazy {
        client.newBuilder().addNetworkInterceptor(dev.asfakul.yumeiro.network.PublicOnly)
            .addNetworkInterceptor(dev.asfakul.yumeiro.network.AccountCookies.Strip).build()
    }
    @Volatile private var result: String? = null
    @Volatile private var failure: String? = null
    @Volatile var site: String = plugin.site
        private set
    /** B7: a request of this source ended on another site (the site moved or was taken over); null = none since [clearAway]. */
    @Volatile var awayHost: String? = null
        private set
    fun clearAway() { awayHost = null }
    /** B7: the plugin's own cover-image headers (`imageRequestInit.headers`), empty when it gives none. */
    @Volatile private var imageInit: Map<String, String> = emptyMap()

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun runtime(): QuickJs {
        js?.let { return it }
        val q = QuickJsGuard.create(Dispatchers.IO.limitedParallelism(1))
        // BUG-021: a runtime whose start failed (plugin error, stopped) is closed here; it was in no field before.
        var ready = false
        try {
            q.memoryLimit = 96L * 1024 * 1024
            q.maxStackSize = 2L * 1024 * 1024
            q.evaluationTimeoutMillis = LOAD_TIMEOUT_MS
            q.defineBinding("__ktFetch", FunctionBinding<String> { args -> fetch(args.getOrNull(0)?.toString().orEmpty(), args.getOrNull(1)?.toString() ?: "{}") })
            q.defineBinding("__result", FunctionBinding<Any?> { args -> result = args.getOrNull(0)?.toString(); null })
            q.defineBinding("__error", FunctionBinding<Any?> { args -> failure = args.getOrNull(0)?.toString() ?: "error"; null })
            val assets = context.applicationContext.assets
            q.evaluate<Any?>(assets.open("js/lnreader_cheerio.js").bufferedReader().use { it.readText() }, "cheerio.js", false)
            q.evaluate<Any?>(assets.open("js/lnreader_harness.js").bufferedReader().use { it.readText() }, "harness.js", false)
            q.evaluate<Any?>("__loadPlugin(${JsonPrimitive(plugin.id)}, ${JsonPrimitive(code)})", "plugin.js", false)
            runCatching { q.evaluate<String>("__pluginInfo(${JsonPrimitive(plugin.id)})", "info.js", false) }.getOrNull()?.let { info ->
                runCatching { JSONObject(info).optString("site") }.getOrNull()?.takeIf { it.startsWith("http") }?.let { site = it }
                runCatching { NovelImageHeaders.fromInfo(JSONObject(info)) }.getOrNull()?.let { imageInit = it }
            }
            NovelImageHeaders.remember(plugin.id, NovelImageHeaders.forCovers(site, imageInit))
            q.evaluationTimeoutMillis = CALL_TIMEOUT_MS
            ready = true
        } finally {
            if (!ready) runCatching { QuickJsGuard.close(q) }
        }
        js = q
        return q
    }

    /** BUG-021: a call holds this engine's lock now, so [NovelSources] lets an idle engine go first. */
    val busy: Boolean get() = mutex.isLocked

    /** `plugin.method(...args)` with promises awaited; the plugin's JSON answer. */
    suspend fun call(method: String, args: List<JsonElement>): JsonElement = call(method, args, hops = 0)

    private suspend fun call(method: String, args: List<JsonElement>, hops: Int): JsonElement {
        // BUG-021: [close] waits for this lock, so a running call always ends on a live runtime.
        val answer = mutex.withLock { if (closed) null else callLocked(method, args) }
        if (answer != null) return answer
        if (hops >= MAX_HOPS) throw IllegalStateException(STOPPED)
        val next = reopen?.invoke()?.takeIf { it !== this } ?: throw IllegalStateException(STOPPED)
        return next.call(method, args, hops + 1)
    }

    private suspend fun callLocked(method: String, args: List<JsonElement>): JsonElement {
        val q = try { runtime() } catch (e: QuickJsInterruptedException) { stopped(e) }
        try {
            result = null; failure = null
            val a = JsonPrimitive(JsonArray(args).toString())
            q.evaluate<Any?>(
                "__callPlugin(${JsonPrimitive(plugin.id)}, ${JsonPrimitive(method)}, $a).then(__result, function (e) { __error(String((e && e.message) || e)); })",
                "call.js", false,
            )
            var spins = 0
            while (result == null && failure == null && spins++ < 200) q.evaluate<Any?>("0", "tick.js", false)
            failure?.let { throw IllegalStateException(friendly(it)) }
            return kotlinx.serialization.json.Json.parseToJsonElement(result ?: "null")
        } catch (e: QuickJsInterruptedException) {
            stopped(e)
        }
    }

    /** The synchronous request the harness asks for; runs on this engine's own JS thread (never the main one). */
    private fun fetch(url: String, initJson: String): String {
        val init = runCatching { JSONObject(initJson) }.getOrDefault(JSONObject())
        val method = init.optString("method", "GET").uppercase()
        val b = Request.Builder().url(url)
        var hasUa = false
        init.optJSONObject("headers")?.let { h ->
            for (k in h.keys()) {
                val v = h.optString(k)
                if (k.equals("user-agent", true)) hasUa = true
                runCatching { b.header(k, v) }
            }
        }
        if (!hasUa) b.header("User-Agent", dev.asfakul.yumeiro.online.web.BrowserCheck.userAgent())
        val body = init.opt("body")?.takeIf { it != JSONObject.NULL }?.toString()
        if (method != "GET" && method != "HEAD") {
            val type = init.optJSONObject("headers")?.let { h -> h.keys().asSequence().firstOrNull { it.equals("content-type", true) }?.let { h.optString(it) } }
            b.method(method, (body ?: "").toRequestBody((type ?: "application/x-www-form-urlencoded").toMediaTypeOrNull()))
        }
        val out = JSONObject()
        try {
            var req = b.build()
            var hops = 0
            while (true) {
                val next: String? = guarded.newCall(req).execute().use { r ->
                    val finalUrl = r.request.url.toString()
                    val src = r.body.source()
                    src.request(MAX_BODY)
                    val text = src.buffer.readUtf8(minOf(src.buffer.size, MAX_BODY))
                    // B7: a tiny "Loading..." page that moves on by script or meta refresh is followed like a browser
                    // would (GET only, at most twice); everything else goes to the plugin as it came.
                    val hop = if (method == "GET" && hops < 2 && r.isSuccessful) NovelSiteCheck.interstitialTarget(text, finalUrl)?.takeIf { it != finalUrl } else null
                    if (hop == null) {
                        out.put("status", r.code)
                        out.put("url", finalUrl)
                        NovelSiteCheck.awayHost(url, finalUrl, site)?.let { awayHost = it }
                        val hs = JSONObject()
                        for (name in r.headers.names()) hs.put(name, r.headers(name).joinToString(", "))
                        out.put("headers", hs)
                        out.put("body", text)
                    }
                    hop
                }
                if (next == null) break
                hops++
                req = req.newBuilder().url(next).header("Referer", req.url.toString()).build()
            }
        } catch (e: java.io.IOException) {
            NovelSiteCheck.cleartextHost(e.message)?.let { h -> NovelSiteCheck.awayHost(url, "http://$h/", site)?.let { awayHost = it } }
            out.put("status", 0); out.put("url", url); out.put("headers", JSONObject()); out.put("body", "")
        }
        return out.toString()
    }

    /** Tests: one plugin request, as the harness would ask for it. */
    @androidx.annotation.VisibleForTesting
    internal fun fetchForTest(url: String, initJson: String): String = fetch(url, initJson)

    /**
     * BUG-021: closes the runtime once no call runs in it. Before, the cache and install / rollback / uninstall
     * closed it at once, also while "All sources" ran a call in it (QuickJsGuard serialises create and close only).
     * A call that comes later asks [reopen] for the source's engine now.
     */
    fun close() {
        closed = true
        if (mutex.tryLock()) {
            try { closeRuntime() } finally { mutex.unlock() }
        } else {
            CLOSER.launch { mutex.withLock { closeRuntime() } }
        }
    }

    /** SRC-1: a stopped script may be mid-run; close its runtime so the next call starts clean. */
    private fun stopped(e: QuickJsInterruptedException): Nothing {
        closeRuntime()
        throw IllegalStateException(STOPPED, e)
    }

    /** Under [mutex] only (a call that was stopped, or [close]). */
    private fun closeRuntime() { runCatching { js?.let(QuickJsGuard::close) }; js = null }

    @androidx.annotation.VisibleForTesting
    internal val isClosed: Boolean get() = closed

    companion object {
        const val LOAD_TIMEOUT_MS = 25_000L
        const val CALL_TIMEOUT_MS = 60_000L
        /** BUG-021: how many closed engines one call may pass on to (an update during the call, then another). */
        private const val MAX_HOPS = 2
        /** BUG-021: closes that wait for a running call. */
        private val CLOSER = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        const val MAX_BODY = 8L * 1024 * 1024
        val STOPPED: String get() = tr(R.string.this_source_took_too_long_and, "This source took too long and was stopped")

        /** Plugin errors are written for developers; say what the reader can do. */
        fun friendly(raw: String): String {
            val l = raw.lowercase()
            return when {
                "security check" in l || "cloudflare" in l || "captcha" in l -> tr(R.string.site_asks_check, "The site asks for a check. Open it in the browser once, then try again.")
                "unknown method" in l -> tr(R.string.source_cant_do_that, "This source can't do that.")
                else -> raw.lineSequence().first().take(160)
            }
        }
    }
}

/** Reads a JSON string field. */
internal fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
