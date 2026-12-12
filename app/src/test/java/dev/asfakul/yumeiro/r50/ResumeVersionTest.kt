/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r50

import dev.asfakul.yumeiro.online.OnlineHistory
import org.junit.Assert.assertEquals
import org.junit.Test

/** r50 items 40/46: "Resume here" keeps the version the title was watched in on the other source. */
class ResumeVersionTest {
    @Test fun sameNameWins() = assertEquals("Dub", OnlineHistory.resumeVersion("Dub", listOf("Sub", "Dub"), "Sub"))

    @Test fun sameKindUnderAnotherName() {
        assertEquals("English Dub", OnlineHistory.resumeVersion("dub", listOf("Japanese Sub", "English Dub"), "Japanese Sub"))
        assertEquals("SUB", OnlineHistory.resumeVersion("Sub", listOf("DUB", "SUB"), "DUB"))
    }

    @Test fun unknownOrMissingKeepsThePageVersion() {
        assertEquals("Sub", OnlineHistory.resumeVersion("Default", listOf("Sub", "Dub"), "Sub"))
        assertEquals("Sub", OnlineHistory.resumeVersion("Raw", listOf("Sub", "Dub"), "Sub"))
        assertEquals("Main", OnlineHistory.resumeVersion("", listOf("Main"), "Main"))
    }
}
