/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** Fixtures: each initialiser counts how often it ran; [WarmFxBoom] throws from its initialiser. */
object WarmFxCounts {
    val a = AtomicInteger()
    val b = AtomicInteger()
    val nested = AtomicInteger()
}

object WarmFxA {
    init {
        WarmFxCounts.a.incrementAndGet()
    }
}

object WarmFxB {
    init {
        WarmFxCounts.b.incrementAndGet()
    }
}

class WarmFxOuter {
    object Inner {
        init {
            WarmFxCounts.nested.incrementAndGet()
        }
    }
}

object WarmFxBoom {
    init {
        if (WarmFxCounts.a.get() >= 0) error("initialiser failure on purpose")
    }
}

private class Holders(override val owner: String, override val classNames: List<String>) : PatternHolders

class PatternWarmupTest {
    private val pkg = "dev.asfakul.yumeiro.text"
    private val loader = PatternWarmupTest::class.java.classLoader

    @Test
    fun ownersAndNamesKeepRegistrationOrder() {
        val w = PatternWarmup()
        w.register(Holders("b", listOf("x.B1", "x.B2")))
        w.register(Holders("a", listOf("x.A1")))
        assertEquals(listOf("b", "a"), w.owners())
        assertEquals(listOf("x.B1", "x.B2", "x.A1"), w.classNames())
    }

    @Test
    fun registeringAnOwnerAgainReplacesItsListInPlace() {
        val w = PatternWarmup()
        w.register(Holders("a", listOf("x.A1")))
        w.register(Holders("b", listOf("x.B1")))
        w.register(Holders("a", listOf("x.A2", "x.A3")))
        assertEquals(listOf("a", "b"), w.owners())
        assertEquals(listOf("x.A2", "x.A3", "x.B1"), w.classNames())
    }

    @Test
    fun aNameListedTwiceIsReturnedOnce() {
        val w = PatternWarmup()
        w.register(Holders("a", listOf("x.Same", "x.A")))
        w.register(Holders("b", listOf("x.Same")))
        assertEquals(listOf("x.Same", "x.A"), w.classNames())
    }

    @Test(expected = IllegalArgumentException::class)
    fun aBlankOwnerIsRefused() {
        PatternWarmup().register(Holders(" ", listOf("x.A")))
    }

    @Test
    fun runInitialisesFoundClassesAndSortsOutTheRest() {
        val w = PatternWarmup()
        w.register(Holders("a", listOf("$pkg.WarmFxA", "$pkg.NoSuchHolder", "$pkg.WarmFxOuter\$Inner")))
        w.register(Holders("b", listOf("$pkg.WarmFxBoom", "$pkg.WarmFxB")))
        val r = w.run(loader)
        assertEquals(3, r.initialized)
        assertEquals(listOf("$pkg.NoSuchHolder"), r.missing)
        assertEquals(listOf("$pkg.WarmFxBoom"), r.failed)
        assertFalse(r.clean)
        assertEquals(1, WarmFxCounts.a.get())
        assertEquals(1, WarmFxCounts.b.get())
        assertEquals(1, WarmFxCounts.nested.get())
        // A second run finds the classes again but the JVM runs an initialiser once only.
        val again = w.run(loader)
        assertEquals(3, again.initialized)
        assertEquals(1, WarmFxCounts.a.get())
    }

    @Test
    fun aRunWithEveryClassFoundIsClean() {
        val w = PatternWarmup()
        w.register(Holders("a", listOf("$pkg.WarmFxA")))
        val r = w.run(loader)
        assertTrue(r.clean)
        assertEquals(1, r.initialized)
    }

    @Test
    fun aFailedInitialiserAloneMakesTheRunNotClean() {
        val w = PatternWarmup()
        w.register(Holders("a", listOf("$pkg.WarmFxBoom")))
        val r = w.run(loader)
        assertEquals(emptyList<String>(), r.missing)
        assertEquals(listOf("$pkg.WarmFxBoom"), r.failed)
        assertFalse(r.clean)
    }

    @Test
    fun anEmptyRegistryRunsCleanAndDoesNothing() {
        val r = PatternWarmup().run(loader)
        assertTrue(r.clean)
        assertEquals(0, r.initialized)
    }
}
