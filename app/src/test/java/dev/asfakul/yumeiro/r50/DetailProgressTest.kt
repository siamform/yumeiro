/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r50

import dev.asfakul.yumeiro.online.DetailProgress
import dev.asfakul.yumeiro.online.OnlineEpisode
import dev.asfakul.yumeiro.online.OnlineHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** r50 items 46 / 47: the title page against the whole watch history (any source, any Sub / Dub, the season on screen). */
class DetailProgressTest {
    private fun ep(data: String, s: Int?, e: Int?) = OnlineEpisode(data, null, s, e, null, null, null)
    private fun h(api: String, url: String, name: String, data: String?, s: Int?, n: Int?, pos: Long, dur: Long, at: Long = 1L, version: String = "Sub") =
        OnlineHistory.Entry(api, url, name, null, emptyMap(), null, version, data, n?.let { "E$it" }, pos, dur, at, season = s, number = n)

    private val sub = (1..12).map { ep("sub/s1e$it", 1, it) } + (1..10).map { ep("sub/s2e$it", 2, it) }
    private val dub = (1..12).map { ep("dub/s1e$it", 1, it) } + (1..10).map { ep("dub/s2e$it", 2, it) }

    @Test fun sameTitleTakesOwnAndOtherSourcesNotOtherTitlesOrKinds() {
        val list = listOf(
            h("A", "a/1", "Frieren", "x", 1, 3, 10, 100),
            h("B", "b/9", "Frieren", "y", 1, 5, 10, 100),
            h("C", "c/2", "Frieren", null, null, null, 10, 100), // a movie of the same name
            h("D", "d/3", "Other show", "z", 1, 2, 10, 100),
        )
        assertEquals(listOf("A", "B"), DetailProgress.sameTitle(list, "A", "a/1", "Frieren", series = true).map { it.api })
    }

    @Test fun watchedOnAnotherSourceCountsInTheOverview() {
        // Watched S1E5 to the end on extension B (Sub); the page is extension A in Dub: E1-E5 count, nothing finished here.
        val hist = listOf(h("B", "b/9", "Show", "b-ep5", 1, 5, 95, 100))
        val s1 = DetailProgress.overviewEpisodes(dub, seasonCount = 2, seasonNumber = 1)
        assertEquals(12, s1.size)
        assertEquals(5, DetailProgress.watchedCount(s1, { false }, hist))
        // Halfway through E5: E1-E4.
        assertEquals(4, DetailProgress.watchedCount(s1, { false }, listOf(h("B", "b/9", "Show", "b-ep5", 1, 5, 40, 100))))
        // Season 2 on screen: nothing of it watched.
        assertEquals(0, DetailProgress.watchedCount(DetailProgress.overviewEpisodes(dub, 2, 2), { false }, hist))
    }

    @Test fun finishedHereStillCounts() {
        val s2 = DetailProgress.overviewEpisodes(sub, 2, 2)
        assertEquals(2, DetailProgress.watchedCount(s2, { it.data == "sub/s2e7" || it.data == "sub/s2e9" }, emptyList()))
    }

    @Test fun oneSeasonCountsAll() = assertEquals(sub.size, DetailProgress.overviewEpisodes(sub, 1, null).size)

    @Test fun resumeFindsTheEpisodeInTheOtherVersion() {
        val watchedSub = h("A", "a/1", "Show", "sub/s2e3", 2, 3, 300_000, 1_400_000, version = "Sub")
        assertEquals(sub.indexOfFirst { it.data == "sub/s2e3" }, DetailProgress.resumeIndex(watchedSub, sub))
        assertEquals(dub.indexOfFirst { it.data == "dub/s2e3" }, DetailProgress.resumeIndex(watchedSub, dub))
        assertNull(DetailProgress.resumeIndex(null, dub))
    }

    @Test fun crossResumeSpot() {
        val watchedSub = h("A", "a/1", "Show", "sub/s2e3", 2, 3, 300_000, 1_400_000)
        val dubE3 = dub.first { it.data == "dub/s2e3" }
        assertEquals(300_000L, DetailProgress.crossResumeMs(watchedSub, dubE3, isResume = true))
        assertNull("same episode data: its own saved spot is used", DetailProgress.crossResumeMs(watchedSub, sub.first { it.data == "sub/s2e3" }, true))
        assertNull("finished", DetailProgress.crossResumeMs(h("A", "a/1", "Show", "sub/s2e3", 2, 3, 1_390_000, 1_400_000), dubE3, true))
        assertNull("not the resume target", DetailProgress.crossResumeMs(watchedSub, dubE3, false))
    }

    @Test fun pickedSeasonPlaysItsFirstEpisode() {
        val s2 = (12 until 22).toList()
        assertEquals("history in season 1, season 2 picked", 12, DetailProgress.playTarget(resume = 4, size = 22, seasonPicked = true, seasonIndexes = s2))
        assertEquals("history in the picked season", 15, DetailProgress.playTarget(15, 22, true, s2))
        assertEquals("nothing picked: continue", 4, DetailProgress.playTarget(4, 22, false, s2))
        assertEquals("no history", 0, DetailProgress.playTarget(null, 22, false, s2))
        assertNull(DetailProgress.playTarget(null, 0, false, emptyList()))
    }
}
