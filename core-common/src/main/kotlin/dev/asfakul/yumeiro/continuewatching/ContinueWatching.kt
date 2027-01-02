/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.continuewatching

import dev.asfakul.yumeiro.event.YuEvent

/*
 * Restructure P2-11b (rebuild ADR-0001 §1, features/widget.md migration contract): the "continue watching" contract.
 * The watch history publishes and implements it; surfaces outside the app (today the home-screen widget) read it, so
 * neither calls the other.
 */

/**
 * What a continue-watching surface shows may have changed. [force] = true: something other than a progress save
 * (a title removed, history cleared, incognito, the app lock, a profile lock, the 18+ settings): re-render now.
 * [force] = false: a progress save of [key] (the title key plus the episode); a surface may throttle repeats of the
 * same key. An event is a signal, never state: a handler reads the current state from [ContinueSource].
 */
data class ContinueStateChanged(val key: String?, val force: Boolean) : YuEvent {
    init {
        require(force || key != null) { "a progress save needs its key" }
    }

    companion object {
        /** A progress save of [key]. */
        fun saved(key: String): ContinueStateChanged = ContinueStateChanged(key, force = false)

        /** Anything else that changes what may be shown. */
        val CHANGED: ContinueStateChanged = ContinueStateChanged(null, force = true)
    }
}

/** The title to continue: what a surface shows, and what it needs to open it again. */
data class ContinueEntry(
    val api: String,
    val url: String,
    val name: String,
    val posterUrl: String?,
    val posterHeaders: Map<String, String>,
    val type: String?,
    val episodeLabel: String?,
    val positionMs: Long,
    val durationMs: Long,
)

/** The newest title the feeds may show (finished titles and, by the 18+ settings, 18+ titles left out). */
fun interface ContinueSource {
    /** Null when there is nothing to continue. Reads a file on first use: call it off the main thread. */
    fun latest(): ContinueEntry?
}

/** A request from outside the app's screens (a widget tap, a shortcut) to open one title. */
data class OpenTitle(val name: String, val url: String, val api: String, val posterUrl: String?, val type: String?)
