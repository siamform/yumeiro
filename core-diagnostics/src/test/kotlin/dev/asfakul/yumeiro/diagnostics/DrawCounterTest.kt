/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** FREEZE-4: draw counts go into the memory trail, and each sample counts only its own 30 s. Old code: no DrawCounter (compile failure). */
class DrawCounterTest {
    @After fun tearDown() = DrawCounter.resetForTests()

    @Test fun drainCountsSinceTheLastDrain() {
        repeat(3) { DrawCounter.hit("home") }
        DrawCounter.hit("live")
        assertEquals("draws home=3 live=1", DrawCounter.drain())
        assertEquals("", DrawCounter.drain())
        DrawCounter.hit("live")
        assertEquals("draws live=1", DrawCounter.drain())
    }
}
