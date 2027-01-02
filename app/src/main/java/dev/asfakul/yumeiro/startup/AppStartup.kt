/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.startup

import android.content.Context
import android.util.Log
import dev.asfakul.yumeiro.performance.startup.StartupPhase
import dev.asfakul.yumeiro.performance.startup.StartupRegistry

/**
 * Restructure Phase 2, P2-2: the app's start-up registry ([StartupRegistry], `:core-android-performance`).
 *
 * - RESTORE: the staged restore or reset ([dev.asfakul.yumeiro.backup.PendingRestore.applyIfAny]), run by
 *   [dev.asfakul.yumeiro.MTApplication.onCreate] before anything reads a setting or a file.
 * - WARM and FIRST_FRAME: [PrefsWarmup]'s settings files and first-screen data, on the `yu-prefs` thread.
 *
 * A feature that moves out of `:app` registers its own first-frame warm-up here instead of the application class
 * calling it. Every context is reduced to the application context, so the restore runs once per process.
 */
object AppStartup {
    private const val TAG = "AppStartup"

    /** The registry. A background task's failure is logged by task name and exception class only (no message). */
    val tasks = StartupRegistry<Context> { name, e -> Log.w(TAG, "start-up task $name failed: ${e.javaClass.name}") }

    init {
        tasks.register(StartupPhase.RESTORE, "backup.PendingRestore.applyIfAny") { dev.asfakul.yumeiro.backup.PendingRestore.applyIfAny(it) }
        PrefsWarmup.register(tasks)
    }

    /** Applies a staged restore or reset on this thread, once per process. Exceptions reach the caller. */
    fun restore(context: Context) = tasks.runRestore(key(context))

    /** Starts the `yu-prefs` warm-up thread (after the restore, which runs here first if it has not yet). */
    fun startWarmup(context: Context): Thread = tasks.startBackground(key(context), PrefsWarmup.THREAD, Thread.NORM_PRIORITY)

    private fun key(context: Context): Context = context.applicationContext ?: context
}
