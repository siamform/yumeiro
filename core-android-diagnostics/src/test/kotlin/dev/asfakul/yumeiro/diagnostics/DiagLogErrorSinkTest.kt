/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Restructure P2-10c: DiagLog.error reaches the feature health (FeatureContainment in :app) through the error sink.
 * Before the move it called FeatureContainment.noteError directly, so every error counted, even the ones logged
 * before Application.onCreate. These pin that nothing is lost. Plain JUnit; NETWORK errors, so no android.util.Log call.
 */
class DiagLogErrorSinkTest {
    private data class Seen(val where: String, val error: Throwable, val at: Long)

    @Before fun setUp() = DiagLog.resetErrorSinkForTests()
    @After fun tearDown() = DiagLog.resetErrorSinkForTests()

    @Test fun anErrorBeforeTheSinkIsHandedOverWithItsOwnTime() {
        val early = IllegalStateException("restore")
        val before = System.currentTimeMillis()
        DiagLog.error("backup restore", early, DiagLog.Cat.NETWORK)
        val after = System.currentTimeMillis()
        assertEquals(1, DiagLog.pendingErrorCount())
        Thread.sleep(5)
        val seen = mutableListOf<Seen>()
        DiagLog.setErrorSink { w, e, at -> seen += Seen(w, e, at) }
        assertEquals(0, DiagLog.pendingErrorCount())
        assertEquals(1, seen.size)
        assertEquals("backup restore", seen[0].where)
        assertSame(early, seen[0].error)
        assertTrue("logged at ${seen[0].at}, not when handed over", seen[0].at in before..after)
    }

    @Test fun afterTheSinkIsSetEveryErrorGoesStraightThrough() {
        val seen = mutableListOf<Seen>()
        DiagLog.setErrorSink { w, e, at -> seen += Seen(w, e, at) }
        val boom = RuntimeException("boom")
        DiagLog.error("online search", boom, DiagLog.Cat.NETWORK)
        // The log throttles repeats of the same place and error for 30 s; the health count never did.
        DiagLog.error("online search", boom, DiagLog.Cat.NETWORK)
        assertEquals(0, DiagLog.pendingErrorCount())
        assertEquals(listOf("online search", "online search"), seen.map { it.where })
        assertSame(boom, seen[1].error)
    }

    @Test fun atMostMaxPendingErrorsWait() {
        repeat(DiagLog.MAX_PENDING + 50) { DiagLog.error("place $it", RuntimeException("e$it"), DiagLog.Cat.NETWORK) }
        assertEquals(DiagLog.MAX_PENDING, DiagLog.pendingErrorCount())
        val seen = mutableListOf<String>()
        DiagLog.setErrorSink { w, _, _ -> seen += w }
        // The first ones are kept (the start-up errors that came first), in order.
        assertEquals((0 until DiagLog.MAX_PENDING).map { "place $it" }, seen)
    }

    @Test fun aSinkThatFailsOnOneWaitingErrorStillGetsTheOthers() {
        DiagLog.error("a", RuntimeException("1"), DiagLog.Cat.NETWORK)
        DiagLog.error("b", RuntimeException("2"), DiagLog.Cat.NETWORK)
        val seen = mutableListOf<String>()
        DiagLog.setErrorSink { w, _, _ -> if (w == "a") error("sink failed") else seen += w }
        assertEquals(listOf("b"), seen)
        assertEquals(0, DiagLog.pendingErrorCount())
    }

    @Test fun theMovedLogStillScrubsLikeCrashReports() {
        val c = DiagLog.clean("GET https://h.example/p?key=SECRET by me@mail.com\nnext token=abc", 300)
        assertTrue(c, !c.contains("SECRET") && !c.contains("me@mail.com") && !c.contains("abc") && !c.contains("\n"))
        assertTrue(c, c.contains("h.example"))
    }
}
