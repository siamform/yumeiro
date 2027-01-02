/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.widget

import java.util.concurrent.atomic.AtomicLong

/**
 * Restructure P2-11a: the widget's rules without Android, each tested on its own (WidgetRulesTest). They were inline in
 * [ContinueWidget]; the behaviour is the same.
 */
internal object WidgetRules {
    /** The same title and episode re-renders at most this often on progress saves. */
    const val THROTTLE_MS: Long = 120_000L

    /** The progress bar's maximum. */
    const val PROGRESS_MAX: Int = 1000

    /**
     * The widget shows nothing while incognito or the app lock is on, or while the open profile is locked (PR-1).
     * [profileHidden] runs only when the first two are off; when it fails the widget hides (fail closed) and
     * [onProfileError] gets the error.
     */
    fun hidden(incognito: Boolean, lockEnabled: Boolean, profileHidden: () -> Boolean, onProfileError: (Throwable) -> Unit = {}): Boolean {
        if (incognito || lockEnabled) return true
        return runCatching(profileHidden).getOrElse { onProfileError(it); true }
    }

    /** Progress in 0..[PROGRESS_MAX]; 0 when the length is unknown. */
    fun progress(positionMs: Long, durationMs: Long): Int =
        if (durationMs > 0) (positionMs * PROGRESS_MAX / durationMs).toInt().coerceIn(0, PROGRESS_MAX) else 0
}

/**
 * Progress saves re-render the widget when the title or episode ([key]) changes, or every [WidgetRules.THROTTLE_MS]
 * for the same one. [reset] makes the next save re-render at once (removed, cleared, incognito, lock).
 */
internal class RenderThrottle(private val windowMs: Long = WidgetRules.THROTTLE_MS) {
    @Volatile private var lastKey: String? = null

    @Volatile private var lastAt = 0L

    /** False when [key] was rendered less than the window ago. */
    fun due(key: String, now: Long): Boolean = !(key == lastKey && now - lastAt < windowMs)

    fun rendered(key: String, now: Long) {
        lastKey = key
        lastAt = now
    }

    fun reset() {
        lastKey = null
    }
}

/**
 * Each render request takes the next number. A render paints only while its number is still the newest, so an older
 * render whose poster loaded late never paints over a newer state (a removed title, incognito, the next title).
 */
internal class RenderGenerations {
    private val newest = AtomicLong()

    fun next(): Long = newest.incrementAndGet()

    /** Runs [paint] when [gen] is the newest request; true when it ran. Paints never overlap. */
    fun paintIfNewest(gen: Long, paint: () -> Unit): Boolean = synchronized(this) {
        if (gen != newest.get()) return false
        paint()
        true
    }
}
