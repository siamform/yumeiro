/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.discord

import dev.asfakul.yumeiro.data.model.AudioTrack
import dev.asfakul.yumeiro.data.model.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Restructure P2-18: the player state reaches :feature-discord exactly as DiscordPresence read it before the move. */
class DiscordAppHooksTest {
    private val track = AudioTrack(id = "7", title = "Idol", artist = "YOASOBI", album = "", durationMs = 213_000, uri = "content://x")

    @Test fun noTrackIsNoMusic() {
        assertNull(DiscordAppHooks.listening(PlaybackState()))
    }

    @Test fun thePlayersDurationWinsAndTheTracksIsTheFallback() {
        val l = DiscordAppHooks.listening(PlaybackState(currentTrack = track, isPlaying = true, currentPositionMs = 5_000, durationMs = 214_500))!!
        assertEquals(DiscordPresence.Listening("7", "Idol", "YOASOBI", 5_000, 214_500, true), l)
        assertEquals(213_000L, DiscordAppHooks.listening(PlaybackState(currentTrack = track, durationMs = 0))!!.durationMs)
    }

    @Test fun pausedStaysPausedAndPositionIsPassedAsIs() {
        val l = DiscordAppHooks.listening(PlaybackState(currentTrack = track, isPlaying = false, currentPositionMs = -3))!!
        assertEquals(false, l.playing)
        assertEquals(-3L, l.positionMs) // DiscordPresence clamps it, as before
    }
}
