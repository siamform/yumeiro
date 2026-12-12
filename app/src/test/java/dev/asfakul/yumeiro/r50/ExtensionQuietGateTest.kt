/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r50

import dev.asfakul.yumeiro.online.ExtensionReview
import dev.asfakul.yumeiro.online.ExtensionReview.Mode
import dev.asfakul.yumeiro.online.ExtensionScanner.Finding
import dev.asfakul.yumeiro.online.ExtensionScanner.Level
import dev.asfakul.yumeiro.online.ExtensionScanner.Report
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** r50 items 2, 3, 5: automatic updates always install; "worth knowing" findings never ask. */
class ExtensionQuietGateTest {
    private val safe = Report(Level.SAFE, emptyList())
    private val caution = Report(Level.CAUTION, listOf(Finding(Level.CAUTION, "Runs JavaScript", "rhino")))
    private val danger = Report(Level.DANGER, listOf(Finding(Level.DANGER, "Loads hidden code", "DexClassLoader")))
    private val danger2 = Report(Level.DANGER, listOf(Finding(Level.DANGER, "Loads hidden code", "x"), Finding(Level.DANGER, "Reads SMS", "y")))
    private val unreadable = Report(Level.DANGER, emptyList(), readable = false)

    @Test fun automaticUpdatesInstallWhateverTheFindings() {
        assertTrue(ExtensionReview.quietGate(Mode.AUTO, true, danger, null))
        assertTrue(ExtensionReview.quietGate(Mode.AUTO, true, danger2, danger))
        assertTrue(ExtensionReview.quietGate(Mode.AUTO, true, caution, null))
        assertFalse("a broken file is never installed", ExtensionReview.quietGate(Mode.AUTO, true, unreadable, null))
    }

    @Test fun worthKnowingNeverAsks() {
        for (m in Mode.values()) {
            assertTrue("$m first install, caution", ExtensionReview.quietGate(m, false, caution, null))
            assertTrue("$m first install, safe", ExtensionReview.quietGate(m, false, safe, null))
            assertTrue("$m update, caution", ExtensionReview.quietGate(m, true, caution, safe))
        }
    }

    @Test fun onlyNewDangerAsks() {
        assertFalse(ExtensionReview.quietGate(Mode.ALWAYS, false, danger, null))
        assertFalse(ExtensionReview.quietGate(Mode.IF_RISKY, false, danger, null))
        assertTrue("same danger as the installed build", ExtensionReview.quietGate(Mode.ALWAYS, true, danger, danger))
        assertFalse("a new danger", ExtensionReview.quietGate(Mode.IF_RISKY, true, danger2, danger))
        assertFalse("installed report unknown", ExtensionReview.quietGate(Mode.ALWAYS, true, danger, null))
    }
}
