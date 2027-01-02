/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.l10n

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Restructure P2-5: [Tr] in its own module. Before start-up (no resources) every call gives its English text; the
 * process tag decides when a language change needs a restart. No Android calls (plain JUnit).
 */
class TrTest {
    @Before fun clear() = Tr.reset()
    @After fun clearAfter() = Tr.reset()

    @Test fun beforeStartUpTheEnglishTextIsShown() {
        assertEquals("Torrent can't play", tr(1, "Torrent can't play"))
        assertEquals("Torrent can't play", Tr.get(1, "Torrent can't play"))
    }

    @Test fun argumentsFillTheEnglishPattern() {
        assertEquals("3 of 7 (bn)", tr(1, "%1\$d of %2\$d (%3\$s)", 3, 7, "bn"))
    }

    @Test fun pluralsPickTheEnglishFormByCount() {
        assertEquals("1 episode", trPlural(1, 1, "%1\$d episode", "%1\$d episodes"))
        assertEquals("0 episodes", trPlural(1, 0, "%1\$d episode", "%1\$d episodes"))
        assertEquals("2 episodes", trPlural(1, 2, "%1\$d episode", "%1\$d episodes"))
        // Explicit arguments replace the count as the format argument.
        assertEquals("2 in Bangla", trPlural(1, 2, "%1\$d in %2\$s", "%1\$s in %2\$s", "2", "Bangla"))
    }

    @Test fun aProcessIsStaleOnlyAfterItMadeTextInAnotherLanguage() {
        assertNull(Tr.processTag)
        assertFalse("nothing made yet", Tr.staleFor("bn"))
        Tr.markProcess("")
        assertEquals("", Tr.processTag)
        assertFalse(Tr.staleFor(""))
        assertTrue(Tr.staleFor("bn"))
        Tr.markProcess("bn")
        assertFalse(Tr.staleFor("bn"))
        assertTrue(Tr.staleFor(""))
    }

    @Test fun resetForgetsTheProcessLanguage() {
        Tr.markProcess("ar")
        Tr.reset()
        assertNull(Tr.processTag)
        assertFalse(Tr.staleFor("bn"))
    }
}
