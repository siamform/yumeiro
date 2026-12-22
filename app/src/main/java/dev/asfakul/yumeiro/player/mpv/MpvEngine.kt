/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.player.mpv

import dev.asfakul.yumeiro.player.VideoPrefs
import dev.asfakul.yumeiro.stream.DrmScheme
import dev.asfakul.yumeiro.stream.StreamRequest

/**
 * r65: when the second engine (libmpv) plays a video (pure, unit-tested in MpvSupportTest).
 * mpv has no Widevine / ClearKey, so protected streams always stay on Media3.
 */
object MpvEngine {
    fun protectedStream(request: StreamRequest?): Boolean = request != null && request.drmScheme != DrmScheme.NONE

    /** Settings › Player engine = mpv: start every unprotected video on mpv. */
    fun startOnMpv(engine: VideoPrefs.Engine, request: StreamRequest?): Boolean =
        engine == VideoPrefs.Engine.MPV && !protectedStream(request)

    /** Auto: a video Media3 failed to decode or read moves to mpv once (never back and forth). */
    fun canSwitch(engine: VideoPrefs.Engine, onMpv: Boolean, request: StreamRequest?): Boolean =
        engine == VideoPrefs.Engine.AUTO && !onMpv && !protectedStream(request)
}
