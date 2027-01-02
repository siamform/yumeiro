/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.stream.model.R

/** What a URL actually returns, decided from content first, then MIME type, then the URL. */
enum class MediaKind(private val text: () -> String) {
    HLS({ tr(R.string.hls_stream, "HLS stream") }),
    DASH({ tr(R.string.mpeg_dash_stream, "MPEG-DASH stream") }),
    SMOOTH({ tr(R.string.smooth_streaming, "Smooth Streaming") }),
    IPTV_PLAYLIST({ tr(R.string.iptv_channel_list, "IPTV channel list") }),
    VIDEO({ tr(R.string.video_file_stream, "Video file / stream") }),
    AUDIO({ tr(R.string.audio_file_stream, "Audio file / stream") }),
    WEB_PAGE({ tr(R.string.web_page, "Web page") }),
    UNKNOWN({ tr(R.string.media_kind_unknown, "Unknown") }),
    ;

    /** ST-07: read in the current language each time (not fixed when the class loads). */
    val label: String get() = text()
}

data class Sniff(val kind: MediaKind, val container: String? = null, val source: String = "content") {
    val format: StreamFormat get() = when (kind) {
        MediaKind.HLS -> StreamFormat.HLS
        MediaKind.DASH -> StreamFormat.DASH
        MediaKind.SMOOTH -> StreamFormat.SMOOTH
        else -> StreamFormat.PROGRESSIVE
    }
    val isPlayableMedia: Boolean get() = kind in setOf(MediaKind.HLS, MediaKind.DASH, MediaKind.SMOOTH, MediaKind.VIDEO, MediaKind.AUDIO)
    val label: String get() = listOfNotNull(kind.label, container).distinct().joinToString(" · ")
}
