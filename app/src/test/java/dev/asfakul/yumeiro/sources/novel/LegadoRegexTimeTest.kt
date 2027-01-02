/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.novel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SO-29: a source's `##pattern##` rule runs with a time limit; a too-slow one is not applied, like a bad pattern. */
class LegadoRegexTimeTest {
    @Test fun rulesStillReplace() {
        assertEquals("Chapter 12", LegadoRules.replace("Chapter 12 (ads)", """\s*\(ads\)"""))
        assertEquals("12", LegadoRules.replace("Chapter 12 of 40", """(\d+)##$1###"""))
    }

    @Test fun aSlowRuleStopsAndLeavesTheText() {
        val text = "a".repeat(200_000)
        val started = System.nanoTime()
        assertEquals(text, LegadoRules.replace(text, """.*x##y"""))
        val tookMs = (System.nanoTime() - started) / 1_000_000
        assertTrue("stopped near the 2 s limit, took $tookMs ms", tookMs < 10_000)
    }
}
