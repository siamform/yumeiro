/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Restructure P2-10f: the generic error-owner lookup moved out of `FeatureContainment.classify`. */
class ErrorOwnersTest {
    private val owners = ErrorOwners(
        listOf("ext" to listOf(".online.Extension", "com.lagradost."), "player" to listOf(".player."), "tg" to listOf(".online.telegram.")),
        last = setOf("ext"),
    )

    private fun err(vararg classes: String, cause: Throwable? = null) = RuntimeException("x", cause).apply {
        stackTrace = classes.map { StackTraceElement(it, "run", "F.kt", 1) }.toTypedArray()
    }

    @Test fun whereIsReadFirst() {
        assertEquals("tg", owners.owner("a.online.telegram.Login", err("a.player.Pl")))
    }

    @Test fun theFirstMatchingFrameWins() {
        assertEquals("player", owners.owner("init", err("java.lang.Thread", "a.player.Pl", "a.online.telegram.Tg")))
        assertEquals("tg", owners.owner("init", err("a.online.telegram.Tg", "a.player.Pl")))
    }

    @Test fun inOneFrameTheLastOwnersAreTriedAfterTheOthers() {
        // Both "ext" (registered first) and "player" match this frame: "ext" is in last, so "player" wins.
        assertEquals("player", owners.owner("init", err("a.player.online.ExtensionHost")))
        assertEquals("ext", owners.owner("init", err("a.online.ExtensionHost")))
        assertEquals("ext", ErrorOwners(listOf("ext" to listOf("Ext"), "p" to listOf("Ext"))).owner("Ext", null))
    }

    @Test fun nothingNamedIsNull() {
        assertNull(owners.owner("init", err("java.lang.Thread")))
        assertNull(owners.owner("init", null))
    }

    @Test fun theCauseChainIsReadToFourThrowables() {
        val deep = (1..3).fold(err("a.player.Pl") as Throwable) { c, _ -> err("java.lang.Thread", cause = c) }
        assertEquals("player", owners.owner("init", deep)) // 4th throwable
        val deeper = err("java.lang.Thread", cause = deep)
        assertNull(owners.owner("init", deeper)) // 5th
    }

    @Test fun fortyFramesEach() {
        val at40 = err(*Array(39) { "java.lang.Thread" }, "a.player.Pl")
        assertEquals("player", owners.owner("init", at40))
        val at41 = err(*Array(40) { "java.lang.Thread" }, "a.player.Pl")
        assertNull(owners.owner("init", at41))
    }

    @Test fun framesAreClassDotMethod() {
        assertEquals(listOf("w", "a.B.run"), ErrorOwners.frames("w", err("a.B")))
        assertEquals(listOf("player", "tg", "ext"), owners.registered.map { it.first })
    }
}
