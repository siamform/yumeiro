/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.scrobble

import dev.asfakul.yumeiro.data.model.AudioTrack
import dev.asfakul.yumeiro.data.model.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Restructure P2-19: the player state reaches :feature-scrobble exactly as Scrobbler.watch read it before the move. */
class ScrobbleAppHooksTest {
    private val track = AudioTrack(id = "7", title = "Idol", artist = "YOASOBI", album = "THE BOOK 2", durationMs = 213_000, uri = "content://x")

    @Test fun noTrackHasNoKeyAndBlankNames() {
        val n = ScrobbleAppHooks.now(PlaybackState(isPlaying = true, currentPositionMs = 4_000, durationMs = 9_000))
        assertNull(n.trackKey)
        assertEquals(Scrobbler.Now(null, "", "", "", true, 4_000, 9_000), n)
    }

    @Test fun theKeyIsQueueIndexAndTrackId() {
        val n = ScrobbleAppHooks.now(PlaybackState(currentTrack = track, currentQueueIndex = 3, isPlaying = true, currentPositionMs = 5_000, durationMs = 214_500))
        assertEquals(Scrobbler.Now("3:7", "YOASOBI", "Idol", "THE BOOK 2", true, 5_000, 214_500), n)
    }

    @Test fun thePlayersDurationWinsAndTheTracksIsTheFallback() {
        assertEquals(213_000L, ScrobbleAppHooks.now(PlaybackState(currentTrack = track, durationMs = 0)).durationMs)
        assertEquals(0L, ScrobbleAppHooks.now(PlaybackState(durationMs = 0)).durationMs)
    }
}
