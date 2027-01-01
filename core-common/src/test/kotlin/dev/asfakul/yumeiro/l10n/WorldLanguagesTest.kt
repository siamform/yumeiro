/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.l10n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Restructure P2-5: the pure half of l10n in :core-common. The codes subtitle settings store stay stable, and the
 * three-letter codes round-trip (the local player's OpenSubtitles search). More cases live in :app's R28SubtitleWorldTest.
 */
class WorldLanguagesTest {
    @Test fun canonicalCodesAreStable() {
        assertEquals("pt-br", WorldLanguages.canonical(" PT_BR "))
        assertEquals("pt-br", WorldLanguages.canonical("pob"))
        assertEquals("he", WorldLanguages.canonical("iw"))
        assertEquals("id", WorldLanguages.canonical("in"))
        assertEquals("en", WorldLanguages.canonical("en-GB"))
        assertEquals("bn", WorldLanguages.canonical("bn"))
    }

    @Test fun threeLetterCodesRoundTrip() {
        assertEquals("fre", WorldLanguages.iso3("fr"))
        assertEquals("ger", WorldLanguages.iso3("de"))
        assertEquals("pob", WorldLanguages.iso3("pt-br"))
        assertEquals("fr", WorldLanguages.fromIso3("fra"))
        assertEquals("fr", WorldLanguages.fromIso3("fre"))
        assertEquals("pt-br", WorldLanguages.fromIso3("pob"))
        assertEquals("xyz", WorldLanguages.fromIso3("xyz"))
        for (c in listOf("bn", "hi", "ar", "ja", "es")) assertEquals(c, WorldLanguages.fromIso3(WorldLanguages.iso3(c)))
    }

    @Test fun codesHoldBrazilianNextToPortuguese() {
        val codes = WorldLanguages.codes
        assertEquals(codes.size, codes.toSet().size)
        assertEquals(codes.indexOf("pt") + 1, codes.indexOf("pt-br"))
        assertEquals("English", WorldLanguages.englishName("en"))
        // CLDR says "Bangla" from v41 on, "Bengali" before; the JDK's locale data decides which.
        assertTrue(WorldLanguages.name("bn", Locale.ENGLISH) in setOf("Bangla", "Bengali"))
    }

    @Test fun coverageIsZeroForATagNotShipped() {
        assertEquals(0, Coverage.percent("xx-Nope"))
        assertEquals(100, Coverage.percent("en"))
        assertTrue(Coverage.percent("bn") in 1..100)
    }
}
