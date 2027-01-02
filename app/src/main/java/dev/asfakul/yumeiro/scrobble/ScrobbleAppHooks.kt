/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.scrobble

import dev.asfakul.yumeiro.BuildConfig
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.data.model.PlaybackState
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.online.OnlineSettings
import dev.asfakul.yumeiro.security.Privacy

/**
 * Restructure P2-19 (features/scrobble.md level 2): what :feature-scrobble reads from the app. [install] runs early in
 * MTApplication.onCreate, before any screen or the music player can reach LastFm or Scrobbler.
 */
object ScrobbleAppHooks {
    fun install() {
        LastFm.secret = { key -> OnlineSettings.secret(key) }
        LastFm.setSecret = { context, key, value -> OnlineSettings.setSecret(context, key, value) }
        LastFm.builtInKey = BuildConfig.LASTFM_API_KEY
        LastFm.cloudHost = BuildConfig.CLOUD_HOST
        LastFm.versionName = BuildConfig.VERSION_NAME
        LastFm.message = ::text
        Scrobbler.incognito = Privacy.incognito
    }

    /** The LastFm messages; the first three keep the string ids they had before the move, the rest came with SC-01. */
    fun text(m: LastFm.Message): String = when (m) {
        LastFm.Message.OWN_KEY_NEEDED -> tr(R.string.last_fm_needs_your_own_api, m.english)
        LastFm.Message.BUSY -> tr(R.string.last_fm_is_busy_your_plays, m.english)
        LastFm.Message.LINK_UNAVAILABLE -> tr(R.string.yumeiros_last_fm_link_isnt_available, m.english)
        LastFm.Message.SERVER_REFUSED -> tr(R.string.lastfm_server_refused, m.english)
        LastFm.Message.UNREADABLE -> tr(R.string.lastfm_unreadable, m.english)
        LastFm.Message.ERROR_N -> tr(R.string.lastfm_error_n, m.english)
        LastFm.Message.KEY_FIRST -> tr(R.string.lastfm_key_first, m.english)
        LastFm.Message.LINK_EXPIRED -> tr(R.string.sign_in_link_expired, m.english)
        LastFm.Message.TIMED_OUT -> tr(R.string.sign_in_timed_out, m.english)
    }

    /** The player state as the scrobble tracker needs it; the key and the duration fallback are as before the move. */
    fun now(s: PlaybackState): Scrobbler.Now {
        val t = s.currentTrack
        return Scrobbler.Now(
            trackKey = t?.let { "${s.currentQueueIndex}:${it.id}" },
            artist = t?.artist.orEmpty(),
            title = t?.title.orEmpty(),
            album = t?.album.orEmpty(),
            isPlaying = s.isPlaying,
            positionMs = s.currentPositionMs,
            durationMs = s.durationMs.takeIf { it > 0 } ?: (t?.durationMs ?: 0L),
        )
    }
}
