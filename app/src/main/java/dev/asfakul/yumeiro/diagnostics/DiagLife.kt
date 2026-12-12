/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.SystemClock

/**
 * r48 item 30: the app's lifecycle for the diagnostics log: start (with how long the first screen took),
 * screens created / closed, going to the background and back. In release builds the main-thread watchdog
 * runs only while a screen is shown (a one-second tick, no work in the background).
 */
object DiagLife : Application.ActivityLifecycleCallbacks {
    @Volatile private var installed = false
    private var started = 0
    private var firstShown = false

    fun install(app: Application) {
        if (installed) return
        installed = true
        val ver = dev.asfakul.yumeiro.BuildConfig.VERSION_NAME
        DiagLog.log(DiagLog.Cat.LIFECYCLE, "app", "started · $ver · Android ${android.os.Build.VERSION.RELEASE}")
        app.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        DiagLog.log(DiagLog.Cat.LIFECYCLE, activity.javaClass.simpleName, if (savedInstanceState != null) "recreated" else "opened")
    }

    override fun onActivityResumed(activity: Activity) {
        if (firstShown) return
        firstShown = true
        runCatching { dev.asfakul.yumeiro.online.BackgroundLoad.onFirstScreen(activity) } // r50 item 49
        val ms = SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis()
        DiagLog.log(if (ms > 5_000) DiagLog.Cat.PERFORMANCE else DiagLog.Cat.LIFECYCLE, "startup", "first screen after $ms ms")
    }

    override fun onActivityStarted(activity: Activity) {
        started++
        if (started == 1) {
            DiagLog.log(DiagLog.Cat.LIFECYCLE, "app", "on screen")
            if (!dev.asfakul.yumeiro.BuildConfig.DEBUG) runCatching { MainThreadWatchdog.start() }
        }
    }

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
        if (started == 0 && !activity.isChangingConfigurations) {
            DiagLog.log(DiagLog.Cat.LIFECYCLE, "app", "in the background")
            if (!dev.asfakul.yumeiro.BuildConfig.DEBUG) runCatching { MainThreadWatchdog.stop() }
        }
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (!activity.isChangingConfigurations) DiagLog.log(DiagLog.Cat.LIFECYCLE, activity.javaClass.simpleName, "closed")
    }

    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
}
