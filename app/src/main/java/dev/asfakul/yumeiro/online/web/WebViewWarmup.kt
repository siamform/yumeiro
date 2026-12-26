/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.web

import android.content.Context
import android.util.Log
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewStartUpConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * r76 item 73 (root cause of the last app-owned stall, run 51872561669: 717 ms in BrowserCheck.headless at
 * `WebView(ctx)`): the first WebView of a process loads the WebView provider (its classes and native library) on
 * whichever thread asks, and BrowserCheck asked on the main thread. This loads it once on a background thread first
 * (androidx.webkit startUpWebView). UI-thread start-up tasks stay off, so the worker never waits for the main thread
 * (the dead lock BrowserCheck.userAgent avoids). Where the provider supports async start-up it also prepares itself
 * off the main thread; elsewhere only the provider load moves, which is the heavy part.
 */
@androidx.annotation.OptIn(WebViewCompat.ExperimentalAsyncStartUp::class)
object WebViewWarmup {
    private const val TAG = "WebViewWarmup"
    private const val MAX_WAIT_MS = 4_000L
    private val started = AtomicBoolean(false)
    private val done = CompletableDeferred<Unit>()

    val isDone: Boolean get() = done.isCompleted

    /** Starts loading the WebView provider in the background (once per process). Any thread. */
    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val app = context.applicationContext ?: context
        val t0 = android.os.SystemClock.uptimeMillis()
        runCatching {
            val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "yu-webview-warm").apply { priority = Thread.NORM_PRIORITY - 1 } }
            val config = WebViewStartUpConfig.Builder(worker).setShouldRunUiThreadStartUpTasks(false).build()
            WebViewCompat.startUpWebView(app, config) {
                Log.i(TAG, "WebView provider ready in ${android.os.SystemClock.uptimeMillis() - t0} ms")
                done.complete(Unit)
                worker.shutdown()
            }
        }.onFailure { Log.w(TAG, "warm-up not available: ${it.javaClass.simpleName}"); done.complete(Unit) }
    }

    /** Off the main thread: starts the warm-up and waits for it (bounded), so the next WebView(ctx) is cheap. */
    suspend fun await(context: Context) {
        start(context)
        withTimeoutOrNull(MAX_WAIT_MS) { done.await() }
    }
}
