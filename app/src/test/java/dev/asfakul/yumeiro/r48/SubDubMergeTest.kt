/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.online.OnlineEpisode
import dev.asfakul.yumeiro.online.OnlineRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/** r48 item 11: one source must not be listed under both Sub and Dub. */
class SubDubMergeTest {
    private fun eps(vararg d: String) = d.mapIndexed { i, x -> OnlineEpisode(x, null, 1, i + 1, null, null, null) }

    @Test fun identicalSubAndDubBecomeOneVersion() {
        val out = OnlineRepository.mergeSameVersions(linkedMapOf("Sub" to eps("a/1", "a/2"), "Dub" to eps("a/1", "a/2")))
        assertEquals(listOf("Sub"), out.keys.toList())
    }

    @Test fun realDubsStay() {
        val out = OnlineRepository.mergeSameVersions(linkedMapOf("Sub" to eps("a/1", "a/2"), "Dub" to eps("a/1?dub", "a/2?dub")))
        assertEquals(listOf("Sub", "Dub"), out.keys.toList())
    }

    @Test fun shorterDubWithSharedEpisodesStays() {
        val out = OnlineRepository.mergeSameVersions(linkedMapOf("Sub" to eps("a/1", "a/2", "a/3"), "Dub" to eps("a/1", "a/2")))
        assertEquals(listOf("Sub", "Dub"), out.keys.toList())
    }
}
