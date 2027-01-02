/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.asfakul.yumeiro.player.mpv

import androidx.media3.common.PlaybackException

/** r65: mpv's error codes as Media3's, so the existing recovery (link failover, the next source) handles them. */
object MpvErrors {
    fun code(mpvError: Int): Int = when (mpvError) {
        -13 -> PlaybackException.ERROR_CODE_IO_UNSPECIFIED // loading failed: network / HTTP, the link chain decides
        -16, -17 -> PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        -18 -> PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        -14 -> PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
        -15 -> PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        else -> PlaybackException.ERROR_CODE_UNSPECIFIED
    }

    fun toPlaybackException(mpvError: Int): PlaybackException =
        PlaybackException("mpv could not play this file (mpv error $mpvError)", null, code(mpvError))
}
