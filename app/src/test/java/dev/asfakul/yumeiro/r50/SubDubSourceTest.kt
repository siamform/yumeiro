/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r50

import dev.asfakul.yumeiro.online.AudioLanguages
import dev.asfakul.yumeiro.online.OnlineLink
import dev.asfakul.yumeiro.online.OnlineRepository
import dev.asfakul.yumeiro.online.OtherSources
import dev.asfakul.yumeiro.ui.screens.watch.AudioSplit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** r50 item 11 (owner: "in source, sub and dub show the same source"): links not tied to Sub / Dub aren't labelled by it. */
class SubDubSourceTest {
    private fun link(name: String, unknown: Boolean = false) = OnlineLink(name, name, "https://x.invalid/$name", null, 720, false, false, emptyMap(), audioUnknown = unknown)

    @Test fun otherSiteWithoutSubDubIsUnknownWhileSubOrDubPlays() {
        assertTrue(OtherSources.audioUnknownFor("Dub", listOf("")))
        assertTrue(OtherSources.audioUnknownFor("Sub", listOf("")))
        assertTrue(OtherSources.audioUnknownFor("Dub", listOf("Original")))
        assertFalse(OtherSources.audioUnknownFor("Dub", listOf("Sub", "Dub")))
        assertFalse("a plain title on a plain site is fine", OtherSources.audioUnknownFor("", listOf("")))
        assertFalse("no Dub there: nothing is played from it", OtherSources.audioUnknownFor("Dub", listOf("Sub")))
    }

    @Test fun unknownLinkIsJudgedByItsOwnNameOnly() {
        assertEquals(AudioLanguages.Kind.DUB, AudioLanguages.ofLink(link("HD-1"), "Dub").kind)
        assertNull(AudioLanguages.ofLink(link("Torrentio 1080p", unknown = true), "Dub").kind)
        assertEquals("its own word still counts", AudioLanguages.Kind.DUB, AudioLanguages.ofLink(link("English Dub", unknown = true), "Sub").kind)
        assertEquals("", link("a", unknown = true).audioVersion("Dub"))
        assertEquals("Dub", link("a").audioVersion("Dub"))
    }

    @Test fun groupsPutUnknownLinksApartFromTheVersion() {
        val texts = listOf("HD-1 HD-1", "Torrentio 1080p Torrentio")
        val before = AudioSplit.groups(texts, "Dub")
        assertEquals("tied to the version: one Dub group", 1, before.size)
        val after = AudioSplit.groups(texts, "Dub", unknown = setOf(1))
        assertEquals(2, after.size)
        assertEquals(AudioSplit.Kind.DUB, after.first { 0 in it.indices }.kind)
        assertNull(after.first { 1 in it.indices }.kind)
    }

    @Test fun dubPreferenceDoesNotPushUnknownLinksDown() {
        val sorted = OnlineRepository.sortLinks(listOf(link("Torrentio", unknown = true), link("HD-1 Sub")), preferAudio = AudioLanguages.DUB_OTHER, version = "Dub")
        assertEquals("the Sub-labelled link goes after the unknown one", "Torrentio", sorted.first().name)
    }

    @Test fun waitForDubIgnoresUnknownLinks() {
        assertFalse(AudioLanguages.waitForPreferredLinks(listOf(link("Torrentio", unknown = true)), "Dub", AudioLanguages.DUB_OTHER))
        assertTrue(AudioLanguages.waitForPreferredLinks(listOf(link("HD-1 Sub")), "Dub", AudioLanguages.DUB_OTHER))
    }
}
