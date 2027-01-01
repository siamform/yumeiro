/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Restructure P2-11a: the widget's rules (features/widget.md, migration contract tests 1-3). Plain JVM, no Android. */
class WidgetRulesTest {
    @Test fun theSameKeyIsThrottledForTwoMinutes() {
        val t = RenderThrottle()
        assertTrue("first save renders", t.due("a|e1", 1_000))
        t.rendered("a|e1", 1_000)
        assertFalse("same key 1 ms later", t.due("a|e1", 1_001))
        assertFalse("same key just inside the window", t.due("a|e1", 1_000 + WidgetRules.THROTTLE_MS - 1))
        assertTrue("same key at the window's end", t.due("a|e1", 1_000 + WidgetRules.THROTTLE_MS))
        assertTrue("another episode renders at once", t.due("a|e2", 1_001))
        assertTrue("another title renders at once", t.due("b|e1", 1_001))
        assertEquals(120_000L, WidgetRules.THROTTLE_MS)
    }

    @Test fun resetMakesTheNextSaveOfTheSameKeyRender() {
        val t = RenderThrottle()
        t.rendered("a|e1", 1_000)
        t.reset()
        assertTrue(t.due("a|e1", 1_001))
    }

    @Test fun onlyTheNewestRenderPaints() {
        val g = RenderGenerations()
        val old = g.next()
        val new = g.next()
        val painted = mutableListOf<Long>()
        assertFalse("an older render does not paint", g.paintIfNewest(old) { painted += old })
        assertTrue(g.paintIfNewest(new) { painted += new })
        assertEquals(listOf(new), painted)
        assertTrue("the newest may paint again (same state)", g.paintIfNewest(new) { painted += new })
        g.next()
        assertFalse("after a newer request it may not", g.paintIfNewest(new) { painted += new })
    }

    @Test fun paintsNeverOverlap() {
        val g = RenderGenerations()
        val gen = g.next()
        val inside = CountDownLatch(1)
        val release = CountDownLatch(1)
        val first = Thread { g.paintIfNewest(gen) { inside.countDown(); release.await(5, TimeUnit.SECONDS) } }.apply { start() }
        assertTrue(inside.await(5, TimeUnit.SECONDS))
        var newer = 0L
        // A newer request is numbered at once, but its paint waits for the one in progress to finish.
        val second = Thread { newer = g.next(); g.paintIfNewest(newer) { } }.apply { start() }
        second.join(300)
        assertTrue("the second paint waits for the first", second.isAlive)
        release.countDown()
        first.join(5_000)
        second.join(5_000)
        assertFalse(second.isAlive)
        assertEquals(gen + 1, newer)
    }

    @Test fun incognitoHidesWithoutAskingTheProfile() {
        var asked = 0
        assertTrue(WidgetRules.hidden(incognito = true, lockEnabled = false, profileHidden = { asked++; false }))
        assertEquals(0, asked)
    }

    @Test fun theAppLockHidesWithoutAskingTheProfile() {
        var asked = 0
        assertTrue(WidgetRules.hidden(incognito = false, lockEnabled = true, profileHidden = { asked++; false }))
        assertEquals(0, asked)
    }

    @Test fun aLockedProfileHides() {
        assertTrue(WidgetRules.hidden(incognito = false, lockEnabled = false, profileHidden = { true }))
    }

    @Test fun nothingOnShows() {
        assertFalse(WidgetRules.hidden(incognito = false, lockEnabled = false, profileHidden = { false }))
    }

    @Test fun aFailingProfileCheckHidesAndIsReported() {
        val boom = IllegalStateException("prefs")
        var reported: Throwable? = null
        assertTrue(WidgetRules.hidden(false, false, profileHidden = { throw boom }, onProfileError = { reported = it }))
        assertSame(boom, reported)
    }

    @Test fun progressIsPerMilleAndClamped() {
        assertEquals(250, WidgetRules.progress(300_000, 1_200_000))
        assertEquals(0, WidgetRules.progress(300_000, 0))
        assertEquals(0, WidgetRules.progress(300_000, -1))
        assertEquals(1000, WidgetRules.progress(2_000_000, 1_200_000))
        assertEquals(0, WidgetRules.progress(-5, 1_200_000))
        assertEquals(1000, WidgetRules.PROGRESS_MAX)
    }
}
