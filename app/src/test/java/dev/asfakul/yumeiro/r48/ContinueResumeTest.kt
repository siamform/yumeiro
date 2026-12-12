/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.online.OnlineDetail
import dev.asfakul.yumeiro.online.OnlineEpisode
import dev.asfakul.yumeiro.online.OnlineHistory
import dev.asfakul.yumeiro.online.OnlineKind
import dev.asfakul.yumeiro.online.OnlineSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** r48 item 38: what a tap in Continue watching plays (straight into the player). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContinueResumeTest {
    private fun eps(prefix: String) = (1..4).map { OnlineEpisode("$prefix-$it", null, 1, it, null, null, 24) }
    private val show = OnlineDetail(
        "Demo", "https://x/a", "Frieren", OnlineKind.ANIME, "Anime", null, null, emptyMap(), null, 2023,
        emptyList(), null, null, null, null, mapOf("Sub" to eps("s"), "Dub" to eps("d")), emptyMap(), emptyList(),
    )
    private fun entry(version: String, data: String?) = OnlineHistory.Entry("Demo", "https://x/a", "Frieren", null, emptyMap(), "Anime",
        version, data, "E2", 300_000L, 1_440_000L, 0L)

    @Test fun playsTheSavedEpisodeOfTheSavedVersion() {
        assertEquals("Dub" to 1, OnlineSession.resumeTarget(show, entry("Dub", "d-2"), "Sub") { false })
    }

    @Test fun aFinishedEpisodeGoesOnToTheNext() {
        assertEquals("Sub" to 2, OnlineSession.resumeTarget(show, entry("Sub", "s-2"), "Sub") { it == "s-2" })
        assertEquals("Sub" to 3, OnlineSession.resumeTarget(show, entry("Sub", "s-4"), "Sub") { true }) // the last one stays
    }

    @Test fun aRenamedVersionIsFoundAndAGoneEpisodeOpensThePage() {
        assertEquals("Dub" to 2, OnlineSession.resumeTarget(show, entry("English", "d-3"), "Sub") { false })
        assertNull(OnlineSession.resumeTarget(show, entry("Sub", "gone"), "Sub") { false })
    }

    @Test fun aMovieResumes() {
        val movie = show.copy(kind = OnlineKind.MOVIE, episodes = emptyMap(), playData = "play")
        assertEquals("Sub" to -1, OnlineSession.resumeTarget(movie, entry("", null), "Sub") { false })
    }
}
