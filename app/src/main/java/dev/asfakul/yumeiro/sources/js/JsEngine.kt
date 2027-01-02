/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.js

import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.R
import android.content.Context
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsInterruptedException
import com.dokar.quickjs.binding.FunctionBinding
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

object JsJson {
    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
    fun JsonObject.arr(k: String): List<JsonElement> = (this[k] as? JsonArray).orEmpty()
}

/** Per-source preferences, with defaults taken from the source's getSourcePreferences(). */
class JsPreferences(context: Context, sourceId: String) {
    private val p = context.getSharedPreferences("js_source_$sourceId", Context.MODE_PRIVATE)
    @Volatile var defaults: Map<String, String> = emptyMap()

    fun get(key: String): Any = p.all[key]?.toString() ?: defaults[key].orEmpty().let { v ->
        when (v) { "true" -> true; "false" -> false; else -> if (v.startsWith("[")) v else v }
    }
    fun getString(key: String, def: String): String = p.getString(key, null) ?: def
    fun setString(key: String, value: String) = p.edit().putString(key, value).apply()

    companion object {
        /** Reads default values out of a getSourcePreferences() result. */
        fun defaultsOf(prefs: JsonArray): Map<String, String> = prefs.mapNotNull { it as? JsonObject }.mapNotNull { o ->
            val key = (o["key"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val list = o["listPreference"] as? JsonObject
            val edit = o["editTextPreference"] as? JsonObject
            val check = (o["checkBoxPreference"] ?: o["switchPreferenceCompat"]) as? JsonObject
            val multi = o["multiSelectListPreference"] as? JsonObject
            val v = when {
                list != null -> {
                    val idx = (list["valueIndex"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
                    ((list["entryValues"] as? JsonArray)?.getOrNull(idx) as? JsonPrimitive)?.contentOrNull
                }
                edit != null -> (edit["value"] as? JsonPrimitive)?.contentOrNull
                check != null -> (check["value"] as? JsonPrimitive)?.contentOrNull
                multi != null -> (multi["values"] as? JsonArray)?.toString()
                else -> null
            } ?: return@mapNotNull null
            key to v
        }.toMap()
    }
}

/**
 * One QuickJS context running one Mangayomi JavaScript source. Calls are serialised; each call
 * returns the JSON the source produced.
 */
class JsEngine(
    private val context: Context, val sourceId: String, private val sourceJson: String, private val code: String,
    /** BUG-021: the source's engine now, asked by a call that finds this one closed; null = removed (tests pass none). */
    private val reopen: (() -> JsEngine?)? = null,
) {
    private val mutex = Mutex()
    private var js: QuickJs? = null
    /** BUG-021: set by [close]; a closed engine never makes a runtime again (one made then was in no map: a leak). */
    @Volatile private var closed = false
    private val prefs = JsPreferences(context, sourceId)
    @Volatile private var result: String? = null
    @Volatile private var failure: String? = null
    private val bridge by lazy { JsBridge(context, NetworkHelper(context).client, prefs) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun runtime(): QuickJs {
        js?.let { return it }
        val q = QuickJsGuard.create(Dispatchers.IO.limitedParallelism(1))
        // BUG-021: a runtime whose start failed (source error, stopped) is closed here; it was in no field before.
        var ready = false
        try {
            q.memoryLimit = 64L * 1024 * 1024
            q.maxStackSize = 2L * 1024 * 1024
            // SRC-1: a script that loops must not hold this source's mutex forever (wall clock per evaluate).
            q.evaluationTimeoutMillis = LOAD_TIMEOUT_MS
            q.defineBinding("sendMessage", FunctionBinding<Any?> { args ->
                bridge.handle(args.getOrNull(0)?.toString().orEmpty(), args.getOrNull(1)?.toString() ?: "[]")
            })
            q.defineBinding("__result", FunctionBinding<Any?> { args -> result = args.getOrNull(0)?.toString(); null })
            q.defineBinding("__error", FunctionBinding<Any?> { args -> failure = args.getOrNull(0)?.toString() ?: "error"; null })
            val runtime = context.assets.open("js/mangayomi_runtime.js").bufferedReader().use { it.readText() }
                .replace("__SOURCE__", sourceJson)
            q.evaluate<Any?>(runtime, "runtime.js", false)
            q.evaluate<Any?>(code + "\nvar extention = new DefaultExtension();", "source.js", false)
            runCatching { q.evaluate<String>("JSON.stringify(extention.getSourcePreferences() || [])", "prefs.js", false) }.getOrNull()
                ?.let { prefs.defaults = JsPreferences.defaultsOf(JsJson.json.parseToJsonElement(it) as JsonArray) }
            q.evaluationTimeoutMillis = CALL_TIMEOUT_MS
            ready = true
        } finally {
            if (!ready) runCatching { QuickJsGuard.close(q) }
        }
        js = q
        return q
    }

    /** Calls `extention.<expr>` (awaiting promises) and parses its JSON result. */
    suspend fun call(expr: String): JsonElement = call(expr, hops = 0)

    private suspend fun call(expr: String, hops: Int): JsonElement {
        // BUG-021: [close] waits for this lock, so a running call always ends on a live runtime.
        val answer = mutex.withLock { if (closed) null else callLocked(expr) }
        if (answer != null) return answer
        if (hops >= MAX_HOPS) throw IllegalStateException(STOPPED)
        val next = reopen?.invoke()?.takeIf { it !== this } ?: throw IllegalStateException(STOPPED)
        return next.call(expr, hops + 1)
    }

    private suspend fun callLocked(expr: String): JsonElement {
        val q = try { runtime() } catch (e: QuickJsInterruptedException) { stopped(e) }
        try {
            result = null; failure = null
            q.evaluate<Any?>("__call(() => extention.$expr).then(__result, e => __error(String((e && e.stack) || e)))", "call.js", false)
            // Promise callbacks run as pending jobs; give the job queue a few turns if needed.
            var spins = 0
            while (result == null && failure == null && spins++ < 50) q.evaluate<Any?>("0", "tick.js", false)
            failure?.let { throw IllegalStateException(it.lineSequence().first()) }
            return JsJson.json.parseToJsonElement(result ?: "null")
        } catch (e: QuickJsInterruptedException) {
            // SRC-1: the runtime may be mid-script; close it so the next call starts clean.
            stopped(e)
        } finally {
            bridge.reset()
        }
    }

    suspend fun headers(url: String): Map<String, String> = runCatching {
        (call("getHeaders(${JsonPrimitive(url)})") as? JsonObject)?.mapValues { (_, v) -> (v as? JsonPrimitive)?.contentOrNull.orEmpty() }
    }.getOrNull().orEmpty()

    /**
     * BUG-021: closes the runtime once no call runs in it. Before, install / rollback / clear data / uninstall closed
     * it at once, also while a call ran in it (QuickJsGuard serialises create and close only). A later call asks
     * [reopen] for the source's engine now.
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
        /** BUG-021: how many closed engines one call may pass on to. */
        private const val MAX_HOPS = 2
        /** BUG-021: closes that wait for a running call. */
        private val CLOSER = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        /** SRC-1: loading the runtime and the source. */
        const val LOAD_TIMEOUT_MS = 20_000L
        /** SRC-1: one call, including the HTTP requests the source makes inside it (Nuvio uses 60 s too). */
        const val CALL_TIMEOUT_MS = 60_000L
        val STOPPED: String get() = tr(R.string.this_source_took_too_long_and, "This source took too long and was stopped")
    }
}
