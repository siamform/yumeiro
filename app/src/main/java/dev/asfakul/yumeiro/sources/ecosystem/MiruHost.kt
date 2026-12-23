/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.ecosystem

import android.content.Context
import android.util.Log
import dev.asfakul.yumeiro.sources.ecosystem.MiruLua.fn
import dev.asfakul.yumeiro.stream.UserAgentPreset
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import java.io.File
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private val NOT_ID = Regex("[^A-Za-z0-9_]")

/**
 * #109 item 6: what a MiruTime plugin may reach outside its sandbox. Network goes only through the script client
 * (SRC-2 private-network guard on every hop, no Google/YouTube session cookies, 5 MB per answer, [MAX_REQUESTS] a
 * call). Preferences are the plugin's own file. `require_lib` reads the repository's shared libraries.
 */
class MiruHost(
    private val context: Context?,
    private val client: OkHttpClient,
    val pluginId: String,
    val baseUrl: String,
    private val libs: (String) -> String?,
) {
    /** The last `show_error` of the call (title + message), shown instead of a bare failure. */
    @Volatile var shownError: String? = null
    private var requests = 0
    var userAgent: String = UserAgentPreset.CHROME.value!!

    fun install(g: Globals) {
        val t: LuaTable = g
        network(t)
        storage(t)
        misc(t, g)
        MiruText.install(t, baseUrl)
        MiruCrypto.install(t)
    }

    // region network

    private fun count() { if (++requests > MAX_REQUESTS) throw LuaError("Too many requests in one call") }

    private fun headersOf(v: LuaValue): Map<String, String> {
        if (!v.istable()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        var k = LuaValue.NIL
        while (true) {
            val n = v.checktable().next(k); k = n.arg1()
            if (k.isnil()) break
            out[k.tojstring()] = n.arg(2).tojstring()
        }
        return out
    }

    private fun request(url: String, cfg: LuaValue, body: String? = null): Request {
        val u = url.toHttpUrlOrNull() ?: throw LuaError("Not a web link: $url")
        val b = Request.Builder().url(u)
            .header("User-Agent", userAgent)
            .header("Referer", "${u.scheme}://${u.host}/")
            .header("Accept-Language", Locale.getDefault().toLanguageTag() + ",en;q=0.8")
        headersOf(if (cfg.istable()) cfg.get("headers") else LuaValue.NIL).forEach { (k, v) -> b.header(k, v) }
        val method = if (cfg.istable()) cfg.get("method").optjstring("GET")!!.uppercase() else "GET"
        when {
            body != null -> {
                val type = headersOf(cfg.get("headers")).entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
                    ?: if (body.trimStart().startsWith("{") || body.trimStart().startsWith("[")) "application/json" else "application/x-www-form-urlencoded"
                b.post(body.toRequestBody(type.toMediaTypeOrNull()))
            }
            method == "HEAD" -> b.head().header("Cache-Control", "no-cache")
            method != "GET" -> throw LuaError("allowed: GET, HEAD")
        }
        return b.build()
    }

    /** One request → `{success, body, code, headers}` (never throws for HTTP or network failures). */
    internal fun fetch(url: String, cfg: LuaValue, body: String? = null): LuaTable {
        count()
        val out = LuaTable()
        val timeout = if (cfg.istable()) cfg.get("timeout").optlong(0) else 0L
        val follow = !(cfg.istable() && cfg.get("followRedirects").isboolean() && !cfg.get("followRedirects").toboolean())
        var c = client
        if (timeout > 0 || !follow) c = c.newBuilder().apply {
            if (timeout > 0) callTimeout(timeout, TimeUnit.MILLISECONDS)
            if (!follow) followRedirects(false).followSslRedirects(false)
        }.build()
        val binary = cfg.istable() && cfg.get("binary").toboolean()
        runCatching {
            c.newCall(request(url, cfg, body)).execute().use { r ->
                val bytes = MiruText.capped(r)
                val charset = if (cfg.istable()) cfg.get("charset").optjstring(null) else null
                out.set("code", r.code)
                out.set("success", LuaValue.valueOf(r.isSuccessful))
                out.set("body", if (binary) byteTable(bytes) else LuaValue.valueOf(MiruText.decode(bytes, charset, r.body.contentType()?.charset())))
                out.set("headers", LuaTable().also { h -> r.headers.names().forEach { n -> h.set(n.lowercase(), r.headers[n].orEmpty()) } })
                out.set("url", r.request.url.toString())
            }
        }.onFailure { e ->
            if (e is LuaError) throw e
            out.set("success", LuaValue.FALSE); out.set("code", -1); out.set("body", ""); out.set("error", e.message.orEmpty())
        }
        return out
    }

    private fun byteTable(b: ByteArray) = LuaTable().also { t -> b.forEachIndexed { i, x -> t.set(i + 1, LuaValue.valueOf(x.toInt() and 0xFF)) } }

    private fun network(t: LuaTable) {
        t.fn("http_get") { a -> fetch(a.checkjstring(1), a.arg(2)) }
        t.fn("http_post") { a -> fetch(a.checkjstring(1), a.arg(3), a.optjstring(2, "")) }
        t.fn("http_get_batch") { a -> batch(a.checktable(1), a.arg(2)) }
        t.fn("get_cookies") { a ->
            val u = a.checkjstring(1).toHttpUrlOrNull() ?: return@fn LuaTable()
            LuaTable().also { out -> client.cookieJar.loadForRequest(u).forEach { out.set(it.name, it.value) } }
        }
        t.fn("set_cookies") { a ->
            val u = a.checkjstring(1).toHttpUrlOrNull() ?: return@fn LuaValue.NIL
            val list = headersOf(a.arg(2)).map { (k, v) -> Cookie.Builder().name(k).value(v).domain(u.host).path("/").build() }
            client.cookieJar.saveFromResponse(u, list); LuaValue.NIL
        }
    }

    /** `http_get_batch`: up to 6 at once, same order as asked; a failed one is `{success=false, code=-1}`. */
    private fun batch(items: LuaTable, cfg: LuaValue): LuaTable {
        val n = items.length()
        val pool = Executors.newFixedThreadPool(minOf(6, maxOf(1, n)))
        try {
            val jobs = (1..n).map { i ->
                val it = items.get(i)
                val (url, own) = if (it.istable()) it.get("url").tojstring() to merged(cfg, it) else it.tojstring() to cfg
                pool.submit(Callable { runCatching { fetch(url, own) }.getOrElse { e -> if (e is LuaError && "Too many" in e.message.orEmpty()) throw e; failed() } })
            }
            return LuaTable().also { out -> jobs.forEachIndexed { i, f -> out.set(i + 1, runCatching { f.get(60, TimeUnit.SECONDS) }.getOrElse { failed() }) } }
        } finally { pool.shutdownNow() }
    }

    private fun failed() = LuaTable().also { it.set("success", LuaValue.FALSE); it.set("code", -1); it.set("body", "") }

    private fun merged(base: LuaValue, own: LuaValue): LuaTable {
        val m = LuaTable()
        listOf(base, own).filter { it.istable() }.forEach { src ->
            listOf("charset", "binary", "followRedirects", "timeout", "method").forEach { k -> src.get(k).takeUnless { it.isnil() }?.let { m.set(k, it) } }
        }
        m.set("headers", LuaTable().also { h -> (headersOf(base.get("headers")) + headersOf(own.get("headers"))).forEach { (k, v) -> h.set(k, v) } })
        return m
    }

    // endregion

    // region storage + misc

    private fun prefs() = context?.getSharedPreferences("mirutime_" + pluginId.replace(NOT_ID, "_"), Context.MODE_PRIVATE)

    private fun storage(t: LuaTable) {
        t.fn("get_preference") { a -> MiruLua.str(prefs()?.getString(a.checkjstring(1), null)) }
        t.fn("set_preference") { a -> prefs()?.edit()?.putString(a.checkjstring(1), MiruLua.optString(a.arg(2)))?.apply(); LuaValue.NIL }
        // MiruTime reads these from its WebView; Yumeiro has no per-site WebView store for plugins.
        t.fn("get_localStorage") { LuaValue.NIL }
    }

    private fun misc(t: LuaTable, g: Globals) {
        t.fn("sleep") { a -> Thread.sleep(a.checklong(1).coerceIn(0, MAX_SLEEP_MS)); LuaValue.NIL }
        t.fn("os_time") { LuaValue.valueOf(System.currentTimeMillis().toDouble()) }
        t.fn("log_info") { a -> Log.i(TAG, "$pluginId: ${a.optjstring(1, "")}"); LuaValue.NIL }
        t.fn("log_error") { a -> Log.w(TAG, "$pluginId: ${a.optjstring(1, "")}"); LuaValue.NIL }
        t.fn("print") { a -> Log.i(TAG, "$pluginId: ${(1..a.narg()).joinToString(" ") { a.arg(it).tojstring() }}"); LuaValue.NIL }
        t.fn("show_error") { a -> shownError = listOf(a.optjstring(1, ""), a.optjstring(2, "")).filter { it.isNotBlank() }.joinToString(": "); LuaValue.NIL }
        t.fn("get_user_agent") { LuaValue.valueOf(userAgent) }
        t.fn("pow_solve") { LuaValue.NIL }
        t.fn("webview_fetch") { LuaValue.NIL }
        val loaded = HashMap<String, LuaValue>()
        t.fn("require_lib") { a -> requireLib(g, a.checkjstring(1), loaded) }
    }

    private fun requireLib(g: Globals, id: String, loaded: MutableMap<String, LuaValue>): Varargs {
        if (!LIB_ID.matches(id)) throw LuaError("require_lib: invalid id '$id'")
        loaded[id]?.let { return it }
        val code = libs(id) ?: throw LuaError("require_lib: library '$id' is missing")
        loaded[id] = LuaValue.FALSE // a cycle reads false instead of looping
        val lib = g.load(code, "=$id").call()
        if (!lib.istable()) throw LuaError("require_lib: library '$id' returned no table")
        loaded[id] = lib
        return lib
    }

    /** MiruTime's `getUserAgentPreset` names (full or alias) → one of Yumeiro's agents. */
    fun usePreset(name: String?) {
        val n = name?.lowercase()?.trim().orEmpty()
        if (n.isEmpty()) return
        userAgent = when {
            "desktop" in n || "windows" in n || "macos" in n -> UserAgentPreset.DESKTOP.value!!
            "safari" in n || "ios" in n -> UserAgentPreset.SAFARI.value!!
            else -> UserAgentPreset.CHROME.value!!
        }
    }

    // endregion

    companion object {
        private const val TAG = "MiruLua"
        const val MAX_REQUESTS = 60
        const val MAX_SLEEP_MS = 5_000L
        val LIB_ID = Regex("[a-z0-9_]+")

        /** The library folder of [dir] (flat `<id>.lua`, as MiruTime keeps them). */
        fun libReader(dir: File): (String) -> String? = { id -> File(dir, "$id.lua").takeIf { it.isFile }?.readText() }
    }
}
