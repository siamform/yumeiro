/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.telegram.td

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * r34 item 4: a play source keeps a bounded window ahead of the reader. r49 item 43: the window slides every quarter
 * window the reader moves, whether TDLib is still fetching or not, so the download never stops at a window's end.
 */
class TdPlayWindowTest {
    private val mb = 1024L * 1024
    private val w = 32 * mb
    private val step = 8 * mb

    @Test fun slidesOnceTheReaderMovedAStep() {
        // Window asked at 0 (ends at 32 MB): nothing until the reader is 8 MB in, then from the reader.
        assertNull(TdFileSource.slideAt(7 * mb, 32 * mb, w, 900 * mb, step))
        assertEquals(8 * mb, TdFileSource.slideAt(8 * mb, 32 * mb, w, 900 * mb, step))
        assertEquals(20 * mb, TdFileSource.slideAt(20 * mb, 32 * mb, w, 900 * mb, step))
    }

    @Test fun neverPastTheWindowOrTheFileEnd() {
        assertNull(TdFileSource.slideAt(33 * mb, 32 * mb, w, 900 * mb, step))  // outside: a probe or a seek decides
        assertNull(TdFileSource.slideAt(890 * mb, 900 * mb, w, 900 * mb, step)) // the window already reaches the end
        assertNull(TdFileSource.slideAt(10 * mb, -1, w, 900 * mb, step))       // nothing asked yet
        assertNull(TdFileSource.slideAt(10 * mb, 32 * mb, 0, 900 * mb, step))  // downloads (whole file) never slide
    }

    @Test fun resumesAtOnceWhenTdlibStoppedShortOfTheWindow() {
        // Window asked to 32 MB; TDLib went to the index at the end and stopped; 2 MB on disk ahead of the reader.
        assertEquals(1 * mb, TdFileSource.resumeAt(1 * mb, 2 * mb, 32 * mb, 900 * mb, idle = true))
        // Same, but the window reaches past the file's end (short file): still resumes.
        assertEquals(1 * mb, TdFileSource.resumeAt(1 * mb, 2 * mb, 32 * mb, 9 * mb, idle = true))
    }

    @Test fun noResumeWhileFetchingOrWhenTheWindowIsFull() {
        assertNull(TdFileSource.resumeAt(1 * mb, 2 * mb, 32 * mb, 900 * mb, idle = false)) // TDLib still fetching
        assertNull(TdFileSource.resumeAt(1 * mb, 31 * mb, 32 * mb, 900 * mb, idle = true)) // filled: slideAt decides
        assertNull(TdFileSource.resumeAt(1 * mb, 8 * mb, 32 * mb, 9 * mb, idle = true))    // on disk to the file end
        assertNull(TdFileSource.resumeAt(1 * mb, 2 * mb, -1, 900 * mb, idle = true))       // nothing asked yet
        assertNull(TdFileSource.resumeAt(40 * mb, 0, 32 * mb, 900 * mb, idle = true))      // outside: a probe or a seek
    }

    @Test fun startUpReadsWaitUntilTdlibFetchesPastTheOldRun() {
        // A start-up resume found 2 MB on disk from 1 MB (run ends at 3 MB); hold until 6 s from t=0.
        val end = 3 * mb; val until = TdFileSource.HOLD_MAX_MS
        assertTrue(TdFileSource.holdOn(1 * mb, 2 * mb, end, until, now = 0))         // nothing new yet: wait
        assertTrue(TdFileSource.holdOn(2 * mb, 1 * mb, end, until, now = 1_000))     // still the old run: wait
        assertFalse(TdFileSource.holdOn(1 * mb, 2 * mb + 1, end, until, now = 1_000)) // TDLib wrote past it: go
        assertFalse(TdFileSource.holdOn(3 * mb, 0, end, until, now = 1_000))         // reader past the run: go
        assertFalse(TdFileSource.holdOn(1 * mb, 2 * mb, end, until, now = until))    // waited the longest: go
        assertFalse(TdFileSource.holdOn(1 * mb, 2 * mb, -1, until, now = 0))         // no resume: never waits
    }

    @Test fun holdIsShort() {
        assertTrue(TdFileSource.HOLD_MAX_MS in 1_000L..6_000L)
    }

    @Test fun playWindowIsBounded() {
        assertEquals(32 * mb, TdFileSource.PLAY_WINDOW)
    }
}
