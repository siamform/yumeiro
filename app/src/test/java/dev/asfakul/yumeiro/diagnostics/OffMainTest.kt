/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Item 70 (spec D): [OffMain.block] runs the work on any thread, and on the main thread also names the wait in the
 * diagnostics log (Performance, once per place per 30 s). Restructure P2-10e moved it to `:core-android-diagnostics`;
 * it needs a Looper, so the test is here (Robolectric: the test thread is the main thread). Each test uses its own place
 * name, because the 30 s throttle is per process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OffMainTest {
    private fun waits(where: String) = DiagLog.events().count {
        it.cat == DiagLog.Cat.PERFORMANCE && it.where == where && it.msg == "blocking wait on the main thread"
    }

    @Test fun onTheMainThreadTheWaitIsNamedAndTheWorkRuns() {
        val where = "offmain.test.main"
        assertEquals(42, OffMain.block(where) { 41 + 1 })
        assertEquals(1, waits(where))
    }

    @Test fun theSamePlaceIsNamedOncePer30Seconds() {
        val where = "offmain.test.twice"
        OffMain.block(where) { }
        OffMain.block(where) { }
        assertEquals(1, waits(where))
    }

    @Test fun offTheMainThreadNothingIsLogged() {
        val where = "offmain.test.background"
        var got = 0
        val t = Thread { got = OffMain.block(where) { 7 } }
        t.start()
        t.join(10_000)
        assertEquals(7, got)
        assertEquals(0, waits(where))
    }
}
