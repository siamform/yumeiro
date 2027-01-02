/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SO-29: an outside regex on [TimedText] matches as usual and stops when it backtracks past its time. */
class TimedTextTest {
    @Test fun normalPatternsWorkAsOnAString() {
        val text = "Chapter 12: The Start"
        val re = Regex("""Chapter (\d+): (.*)""")
        assertEquals(re.replace(text, "$2 ($1)"), re.replace(TimedText(text, 1_000), "$2 ($1)"))
        assertEquals("12", re.find(TimedText(text, 1_000))?.groupValues?.get(1))
        assertEquals(text, TimedText(text, 1_000).toString())
    }

    @Test fun aBacktrackingPatternStops() {
        // Quadratic on a long text without an x (this JVM short-cuts the classic `(a+)+b`; Android's ICU engine does not).
        val evil = Regex(""".*x""")
        val text = "a".repeat(200_000)
        val started = System.nanoTime()
        val failure = runCatching { evil.find(TimedText(text, 200)) }.exceptionOrNull()
        val tookMs = (System.nanoTime() - started) / 1_000_000
        assertTrue("stopped: $failure", failure is TimedText.TooSlow)
        assertTrue("stopped near its time, took $tookMs ms", tookMs < 5_000)
    }
}
