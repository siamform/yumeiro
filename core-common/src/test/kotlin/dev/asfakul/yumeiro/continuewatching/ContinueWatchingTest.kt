/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.continuewatching

import dev.asfakul.yumeiro.event.EventBus
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Restructure P2-11b: the continue-watching contract. */
class ContinueWatchingTest {
    @Test fun aSaveCarriesItsKeyAndIsNotForced() {
        val e = ContinueStateChanged.saved("Demo|https://x|ep-1")
        assertEquals("Demo|https://x|ep-1", e.key)
        assertFalse(e.force)
    }

    @Test fun changedIsForcedWithoutAKey() {
        assertTrue(ContinueStateChanged.CHANGED.force)
        assertNull(ContinueStateChanged.CHANGED.key)
        assertEquals(ContinueStateChanged(null, true), ContinueStateChanged.CHANGED)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aSaveWithoutAKeyIsRefused() {
        ContinueStateChanged(null, force = false)
    }

    @Test fun aForcedChangeMayKeepAKey() {
        assertEquals("k", ContinueStateChanged("k", force = true).key)
    }

    @Test fun eventsTravelOnTheBusInOrder() = runTest {
        val bus = EventBus()
        val got = mutableListOf<ContinueStateChanged>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { bus.events<ContinueStateChanged>().take(3).toList(got) }
        bus.publish(ContinueStateChanged.saved("a"))
        bus.publish(ContinueStateChanged.CHANGED)
        bus.publish(ContinueStateChanged.saved("b"))
        job.join()
        assertEquals(listOf(ContinueStateChanged.saved("a"), ContinueStateChanged.CHANGED, ContinueStateChanged.saved("b")), got)
    }

    @Test fun aSourceMayHaveNothing() {
        val none = ContinueSource { null }
        assertNull(none.latest())
        val one = ContinueEntry("Demo", "https://x", "Frieren", null, emptyMap(), "TvSeries", "E1", 1, 2)
        assertEquals(one, ContinueSource { one }.latest())
    }
}
