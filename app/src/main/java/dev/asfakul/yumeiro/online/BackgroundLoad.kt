/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import android.app.ActivityManager
import android.content.Context
import java.io.File
import java.util.zip.ZipFile

// Precompiled once (see docs/STABILITY-R15.md).

/**
 * r48 item 34: which extensions may load while the process runs only background work.
 *
 * Owner freeze log freeze-1796958075974 (v2.6.1): a WorkManager job started the process without a screen, the engine
 * loaded every enabled CloudStream plugin, and StreamPlay's load posted `new WebView()` to the main thread
 * (com.phisher98.EnmaDecryptor.startInit). Chromium's first start in a background-priority process is slow; the main
 * thread stayed busy past JobScheduler's stop deadline and Android reported an ANR ("No response to onStopJob").
 *
 * Yumeiro can't change the plugin, so a plugin whose code constructs a WebView waits until the app has a screen (or a
 * foreground service, where a short main-thread start is fine). Everything else loads as before.
 */
object BackgroundLoad {
    private const val WEBVIEW_INIT = "Landroid/webkit/WebView;-><init>"
    private const val PREFS = "yu_ext_bgload"

    /** Keys of enabled extensions held back in this process; [ExtensionManager.loadWaiting] loads them later. */
    val waiting: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Device tests: force the background answer. */
    @Volatile var testBackground: Boolean? = null

    /**
     * True when the process has no visible activity and no foreground service (importance worse than
     * IMPORTANCE_FOREGROUND_SERVICE), i.e. only background jobs run.
     */
    fun mustWait(context: Context): Boolean {
        testBackground?.let { return it }
        if (dev.asfakul.yumeiro.update.AppVisibility.isForeground) return false
        if (com.lagradost.cloudstream3.CommonActivity.activity != null) return false
        val info = ActivityManager.RunningAppProcessInfo()
        runCatching { ActivityManager.getMyMemoryState(info) }.onFailure { return false }
        return importanceIsBackground(info.importance)
    }

    /** Pure → unit tested. */
    internal fun importanceIsBackground(importance: Int): Boolean =
        importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE

    /** Whether the plugin file's code constructs a WebView. Cached per file (name, size, time); read once per build. */
    fun buildsWebViews(context: Context, file: File): Boolean {
        val id = "${file.name}|${file.length()}|${file.lastModified()}"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(id)) return prefs.getBoolean(id, false)
        val answer = runCatching { referencesWebViewInit(file) }.getOrDefault(true) // unreadable → treat as risky
        prefs.edit().apply { prefs.all.keys.filter { it.startsWith(file.name + "|") }.forEach { remove(it) } }.putBoolean(id, answer).apply()
        return answer
    }

    internal fun referencesWebViewInit(file: File): Boolean = ZipFile(file).use { zip ->
        zip.entries().asSequence().filter { isDexEntry(it.name) }.any { e ->
            val bytes = zip.getInputStream(e).use { it.readBytes() }
            WEBVIEW_INIT in ExtensionScanner.parseDex(bytes).methods
        }
    }
}

/** "classes.dex", "classes2.dex" …: the plugin's code (no Regex: this file's statics would compile it on main). */
internal fun isDexEntry(name: String): Boolean =
    name.startsWith("classes") && name.endsWith(".dex") && name.removePrefix("classes").removeSuffix(".dex").all(Char::isDigit)
