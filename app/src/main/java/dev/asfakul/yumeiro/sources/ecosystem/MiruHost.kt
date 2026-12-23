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
import okhttp3.OkHttpClient
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import java.io.File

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
    var userAgent: String = UserAgentPreset.CHROME.value!!
    internal val http = MiruHttp(client) { userAgent }

    internal fun fetch(url: String, cfg: LuaValue) = http.fetch(url, cfg)

    fun install(g: Globals) {
        val t: LuaTable = g
        http.install(t)
        storage(t)
        misc(t, g)
        MiruText.install(t, baseUrl)
        MiruCrypto.install(t)
    }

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

    private fun requireLib(g: Globals, id: String, loaded: MutableMap<String, LuaValue>): Varargs = loaded.getOrPut(id) {
        if (!LIB_ID.matches(id)) luaFail("require_lib: invalid id '$id'")
        val code = libs(id) ?: luaFail("require_lib: library '$id' is missing")
        loaded[id] = LuaValue.FALSE // a cycle reads false instead of looping
        g.load(code, "=$id").call().takeIf { it.istable() } ?: luaFail("require_lib: library '$id' returned no table")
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
