/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

/** Outcome of inspecting a link before (or while) playing it. */
sealed interface Resolution {
    /** Ready for the player. [detected] describes what was found (shown to the user). */
    data class Playable(val request: StreamRequest, val detected: Sniff?) : Resolution

    /** The link is a channel list (M3U / M3U8 / PLS). */
    data class Playlist(val name: String?, val channels: List<StreamRequest>, val source: StreamRequest) : Resolution

    /**
     * A web page whose player builds the stream at runtime: open it in the link finder.
     * [auto]: a known file host whose player the finder starts by itself (TeraBox, DiskWala).
     */
    data class NeedsBrowser(
        val pageUrl: String,
        val reason: String,
        val base: StreamRequest,
        val auto: Boolean = false,
        /** Card title; null = "This is a web page". ADCHAIN-3e: a short link says it is one. */
        val title: String? = null,
    ) : Resolution

    /** Only the platform's own app may play it (YouTube, DRM subscription services). */
    data class Handoff(val url: String, val platform: String, val reason: String) : Resolution

    /** Can't be played; [message] says why and what the user can do. */
    data class Failed(val title: String, val message: String, val suggestDns: Boolean = false) : Resolution
}
