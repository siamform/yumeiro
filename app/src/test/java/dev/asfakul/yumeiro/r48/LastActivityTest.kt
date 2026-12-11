/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.online.OnlineEpisode
import dev.asfakul.yumeiro.online.OnlineHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** r48 item 40: the title page finds the last activity on the same title from any source and resumes the same episode. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LastActivityTest {
    private fun e(api: String, url: String, name: String, data: String?, at: Long, season: Int? = 1, no: Int? = 3) =
        OnlineHistory.Entry(api, url, name, null, emptyMap(), "Anime", "Dub", data, "E3 · Name", 600_000L, 1_440_000L, at,
            season = season, number = no)

    @Test fun findsTheNewestOtherSourceOfTheSameTitle() {
        val list = listOf(
            e("A", "https://a/1", "Frieren: Beyond Journey's End", "a3", 10L),
            e("B", "https://b/9", "frieren beyond journeys end", "b3", 20L),
            e("C", "https://c/1", "Another Show", "c1", 30L),
            e("D", "https://d/1", "Frieren: Beyond Journey's End", null, 40L), // a movie with the same name
        )
        val got = OnlineHistory.elsewhere(list, "Z", "https://z/1", "Frieren - Beyond Journey's End", series = true)
        assertEquals("B", got?.api)
        // The page's own entry is never "elsewhere".
        assertEquals("A", OnlineHistory.elsewhere(list.take(2), "B", "https://b/9", "Frieren: Beyond Journey's End", true)?.api)
        assertNull(OnlineHistory.elsewhere(list, "Z", "https://z/1", "Nothing like it", true))
    }

    @Test fun matchesTheEpisodeBySeasonAndNumber() {
        val eps = listOf(OnlineEpisode("x1", null, 1, 1, null, null, 24), OnlineEpisode("x2", null, 2, 3, null, null, 24),
            OnlineEpisode("x3", null, 1, 3, null, null, 24))
        assertEquals(2, OnlineHistory.episodeIndexFor(e("B", "u", "n", "b", 1L), eps))
        assertEquals(1, OnlineHistory.episodeIndexFor(e("B", "u", "n", "b", 1L, season = 2), eps))
        val noSeason = listOf(OnlineEpisode("y1", null, null, 3, null, null, 24))
        assertEquals(0, OnlineHistory.episodeIndexFor(e("B", "u", "n", "b", 1L), noSeason))
        assertNull(OnlineHistory.episodeIndexFor(e("B", "u", "n", "b", 1L, no = 9), eps))
        assertEquals(-1, OnlineHistory.episodeIndexFor(e("B", "u", "n", null, 1L), eps))
    }

    @Test fun seasonAndNumberSurviveSaving() {
        val back = OnlineHistory.entryFrom(OnlineHistory.entryJson(e("B", "u", "n", "b", 1L, season = 2, no = 7)))
        assertEquals(2, back?.season); assertEquals(7, back?.number)
        val old = OnlineHistory.entryFrom(OnlineHistory.entryJson(e("B", "u", "n", "b", 1L, season = null, no = null)))
        assertNull(old?.season); assertNull(old?.number)
    }
}
