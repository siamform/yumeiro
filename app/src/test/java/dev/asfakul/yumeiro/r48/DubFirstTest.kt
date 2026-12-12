/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.online.AudioLanguages
import dev.asfakul.yumeiro.online.OnlineLink
import dev.asfakul.yumeiro.online.OnlineRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** r48 item 39: Default audio Dub plays a Dub link first, also when the Dub link names its language. */
class DubFirstTest {
    private fun l(name: String, q: Int = 720) = OnlineLink(name, "srv", "https://x/${name.hashCode()}.m3u8", null, q, true, false, emptyMap())

    @Test fun englishDubFitsTheDubChoice() {
        assertTrue(AudioLanguages.prefers(AudioLanguages.classify("HD-1 English Dub"), AudioLanguages.DUB_OTHER))
        assertFalse(AudioLanguages.prefers(AudioLanguages.classify("HD-1 Sub"), AudioLanguages.DUB_OTHER))
        assertTrue(AudioLanguages.prefers(AudioLanguages.classify("HD-1 Sub"), AudioLanguages.ORIG))
    }

    @Test fun dubLinksGoFirstWhenDubIsChosen() {
        // The Sub link has the higher quality (ranks higher); Dub still plays first.
        val sorted = OnlineRepository.sortLinks(listOf(l("Vidstream Sub", q = 1080), l("Vidstream English Dub")), AudioLanguages.DUB_OTHER)
        assertEquals("Vidstream English Dub", sorted.first().name)
        val prepared = OnlineRepository.audioFirst(listOf(l("Server Sub"), l("Server English Dub")), AudioLanguages.DUB_OTHER)
        assertEquals("Server English Dub", prepared.first().name)
    }

    @Test fun theStartWaitsOnlyWhileEveryLinkHasAnotherAudio() {
        assertTrue(AudioLanguages.waitForPreferred(listOf("HD-1 Sub srv"), "", AudioLanguages.DUB_OTHER))
        assertFalse(AudioLanguages.waitForPreferred(listOf("HD-1 Sub srv", "HD-1 English Dub srv"), "", AudioLanguages.DUB_OTHER))
        assertFalse(AudioLanguages.waitForPreferred(listOf("Server 1 srv"), "", AudioLanguages.DUB_OTHER)) // unlabelled never waits
    }
}
