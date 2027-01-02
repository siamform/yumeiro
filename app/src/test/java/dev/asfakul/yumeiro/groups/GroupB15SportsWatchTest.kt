/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.groups

import dev.asfakul.yumeiro.stream.LiveChannelFeed
import dev.asfakul.yumeiro.ui.screens.stream.StreamLaunch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * B15 second pass: Sports → Watch opens Live TV on the person's own sports channels. Split from GroupB15SportsMoreTest
 * in restructure P2-17: the rest moved to :feature-sports with the code; this one reads Live TV (app code).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GroupB15SportsWatchTest {
    @Test fun watchSports_picksTheUsersOwnSportsChannels() {
        fun ch(name: String, group: String?, genre: String? = null) = dev.asfakul.yumeiro.stream.StreamRequest(url = "https://x/$name.m3u8", title = name, group = group, genre = genre)
        val withGroup = LiveChannelFeed.build(listOf("p"), mapOf("p" to listOf(ch("a", "News"), ch("b", "Sports"), ch("c", "Sports"))))
        assertEquals(StreamLaunch.SportsPick(group = "Sports"), StreamLaunch.sportsFilter(withGroup, genreChips = false))
        val withGenre = LiveChannelFeed.build(listOf("p"), mapOf("p" to listOf(ch("a", "US", "News"), ch("b", "UK", "Sport"))))
        assertEquals(StreamLaunch.SportsPick(genre = "Sport"), StreamLaunch.sportsFilter(withGenre, genreChips = true))
        val none = LiveChannelFeed.build(listOf("p"), mapOf("p" to listOf(ch("a", "News"))))
        assertEquals(StreamLaunch.SportsPick(query = "sport"), StreamLaunch.sportsFilter(none, genreChips = false))
        StreamLaunch.watchSports(); assertTrue(StreamLaunch.takeSports()); assertFalse(StreamLaunch.takeSports())
    }
}
