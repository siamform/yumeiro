/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r62

import dev.asfakul.yumeiro.diagnostics.DiagLife
import dev.asfakul.yumeiro.diagnostics.DiagLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * r62: the diagnostics log parts of the "app closes by itself" fix. Split from R62ExitReasonsTest in restructure
 * P2-10b, when ExitReasons and its tests moved to :core-android-diagnostics; DiagLog and DiagLife stay in :app.
 */
class R62DiagnosticsLogTest {
    /** The doubled "app: started": the merge writes old + pre-install events once; later events only by append. */
    @Test fun diagnosticsMergeWritesEachStartOnce() {
        val old = listOf(DiagLog.Event(1, DiagLog.Cat.LIFECYCLE, "app", "started"))
        val before = listOf(DiagLog.Event(2, DiagLog.Cat.LIFECYCLE, "app", "started"))
        val merged = DiagLog.merged(old, before)
        assertEquals(2, merged.size)
        assertEquals(1, merged.count { it.at == 2L })
    }

    /** "first screen after 1746027 ms" was a background process whose screen opened 29 min later. */
    @Test fun startupMetricIgnoresTimeSpentAsABackgroundProcess() {
        val (slow, msg) = DiagLife.startupLine(processStart = 0, created = 1_745_700, resumed = 1_746_027)
        assertFalse(slow)
        assertEquals("first screen after 327 ms (process already running 1745 s for background work)", msg)
        val (coldSlow, cold) = DiagLife.startupLine(processStart = 0, created = 400, resumed = 6_100)
        assertTrue(coldSlow); assertEquals("first screen after 6100 ms", cold)
    }
}
