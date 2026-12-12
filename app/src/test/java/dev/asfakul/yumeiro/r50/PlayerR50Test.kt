/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r50

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import dev.asfakul.yumeiro.online.OnlineSession
import dev.asfakul.yumeiro.player.VideoPrefs
import dev.asfakul.yumeiro.ui.screens.online.PlayerAction
import dev.asfakul.yumeiro.ui.screens.online.PlayerActions
import dev.asfakul.yumeiro.ui.screens.video.PlayerActionRowPlan
import dev.asfakul.yumeiro.ui.screens.video.PlayerActionRowPlan.Item
import dev.asfakul.yumeiro.ui.screens.video.PlayerActionRowPlan.Place
import dev.asfakul.yumeiro.ui.screens.video.PlayerImmersive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** r50 owner items 6, 7, 8, 9, 10, 13: the player's layout rules. */
class PlayerR50Test {
    private fun a(key: String) = PlayerAction(key, Icons.Default.Download, key, key) {}

    // item 6 / 13: a dialog or the notification shade gives focus back; full screen hides the bars again.
    @Test fun immersiveRehidesOnlyInFullScreenWithFocus() {
        assertTrue(PlayerImmersive.rehide(fullscreen = true, inPip = false, windowFocused = true))
        assertFalse(PlayerImmersive.rehide(fullscreen = true, inPip = false, windowFocused = false))
        assertFalse(PlayerImmersive.rehide(fullscreen = true, inPip = true, windowFocused = true))
        assertFalse(PlayerImmersive.rehide(fullscreen = false, inPip = false, windowFocused = true))
    }

    // item 8: one Subtitles item, no separate CC item.
    @Test fun oneSubtitlesItemNoCaptionsItem() {
        val items = PlayerActionRowPlan.items(VideoPrefs.Control.entries.toList(), emptySet(), hasQuality = true,
            pipSupported = true, rotated = false, hasEnhance = false, hasOpenIn = false)
        assertEquals(1, items.count { it == Item.SUBTITLES })
        assertFalse(Item.CAPTIONS in items)
    }

    // item 7: subtitles, quality, audio, speed, aspect under the seek bar; PiP and lock beside the title.
    @Test fun watchingControlsSitUnderTheSeekBar() {
        listOf(Item.SUBTITLES, Item.QUALITY, Item.AUDIO, Item.SPEED, Item.ASPECT).forEach { assertEquals(it.name, Place.ROW, PlayerActionRowPlan.place(it)) }
        listOf(Item.PIP, Item.LOCK).forEach { assertEquals(it.name, Place.TOP, PlayerActionRowPlan.place(it)) }
    }

    // item 7 / 8: online Episodes, Sources and Sub / Dub sit in the row under the seek bar.
    @Test fun onlineSourcesAndVersionGoToTheRow() {
        assertEquals(setOf(PlayerActions.EPISODES, PlayerActions.NEXT, PlayerActions.SOURCES, PlayerActions.VERSION), PlayerActions.ROW_BOTTOM)
    }

    // item 8: Sources names the Sub / Dub it plays when the title has both.
    @Test fun sourcesLabelNamesTheVersion() {
        assertEquals("Source 1/3 · Dub", PlayerActions.sourceLabel("Source 1/3", "Dub", 2))
        assertEquals("Source 1/3", PlayerActions.sourceLabel("Source 1/3", "Dub", 1))
        assertEquals("Source 1/3", PlayerActions.sourceLabel("Source 1/3", "", 2))
    }

    // item 10: no Next in the full-screen row either way.
    @Test fun fullScreenRowHasNoNext() {
        val all = listOf(a(PlayerActions.EPISODES), a(PlayerActions.NEXT), a(PlayerActions.SOURCES))
        listOf(true, false).forEach { c -> assertFalse(PlayerActions.rowActions(all, c).any { it.key == PlayerActions.NEXT }) }
    }

    // item 9: the up-next card gets the episode still, else the banner, else the poster.
    @Test fun upNextArtFallsBackToBannerThenPoster() {
        assertEquals("https://e/still.jpg", OnlineSession.upNextArt("https://e/still.jpg", "https://e/banner.jpg", "https://e/p.jpg"))
        assertEquals("https://e/banner.jpg", OnlineSession.upNextArt(null, "https://e/banner.jpg", "https://e/p.jpg"))
        assertEquals("https://e/banner.jpg", OnlineSession.upNextArt("  ", "https://e/banner.jpg", "https://e/p.jpg"))
        assertEquals("https://e/p.jpg", OnlineSession.upNextArt(null, "", "https://e/p.jpg"))
        assertNull(OnlineSession.upNextArt(null, null, null))
    }
}
