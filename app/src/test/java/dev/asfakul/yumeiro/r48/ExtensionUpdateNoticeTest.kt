/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.online.ExtensionReview
import dev.asfakul.yumeiro.online.ExtensionScanner.Finding
import dev.asfakul.yumeiro.online.ExtensionScanner.Level
import dev.asfakul.yumeiro.online.ExtensionScanner.Report
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** r48 item 2: updates only ask when they bring a finding the installed build didn't have. */
class ExtensionUpdateNoticeTest {
    private val js = Finding(Level.CAUTION, "Defines code at run time", "")
    private val bridge = Finding(Level.CAUTION, "JavaScript bridge in a web page", "")
    private val shell = Finding(Level.DANGER, "Runs system commands", "")

    @Test fun sameInfoFindingsDontAskAgain() {
        assertTrue(ExtensionReview.nothingNew(Report(Level.CAUTION, listOf(js)), Report(Level.CAUTION, listOf(js, bridge))))
    }

    @Test fun aNewFindingStillAsks() {
        assertFalse(ExtensionReview.nothingNew(Report(Level.CAUTION, listOf(js, bridge)), Report(Level.CAUTION, listOf(js))))
        assertFalse(ExtensionReview.nothingNew(Report(Level.DANGER, listOf(js, shell)), Report(Level.CAUTION, listOf(js))))
    }

    @Test fun unknownOrUnreadableAsks() {
        assertFalse(ExtensionReview.nothingNew(Report(Level.CAUTION, listOf(js)), null))
        assertFalse(ExtensionReview.nothingNew(Report(Level.CAUTION, listOf(js), readable = false), Report(Level.CAUTION, listOf(js))))
    }
}
