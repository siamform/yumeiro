/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.discord

import dev.asfakul.yumeiro.data.model.PlaybackState
import dev.asfakul.yumeiro.online.OnlineSettings
import dev.asfakul.yumeiro.player.BackgroundPlaybackWatch
import dev.asfakul.yumeiro.security.Privacy
import kotlinx.coroutines.flow.map

/**
 * Restructure P2-18 (features/discord.md level 2): what :feature-discord reads from the app. [install] runs in
 * MTApplication right before [DiscordPresence.install], so DiscordPresence.init always sees these.
 */
object DiscordAppHooks {
    fun install() {
        DiscordPresence.secret = { key -> OnlineSettings.secret(key) }
        DiscordPresence.setSecret = { context, key, value -> OnlineSettings.setSecret(context, key, value) }
        DiscordPresence.initSecrets = { context -> OnlineSettings.init(context) }
        DiscordPresence.music = BackgroundPlaybackWatch.state.map { listening(it) }
        DiscordPresence.incognito = Privacy.incognito
    }

    /** The player state as the Listening line needs it; the duration falls back to the track's, as before the move. */
    fun listening(s: PlaybackState): DiscordPresence.Listening? {
        val t = s.currentTrack ?: return null
        return DiscordPresence.Listening(
            id = t.id,
            title = t.title,
            artist = t.artist,
            positionMs = s.currentPositionMs,
            durationMs = if (s.durationMs > 0) s.durationMs else t.durationMs,
            playing = s.isPlaying,
        )
    }
}
