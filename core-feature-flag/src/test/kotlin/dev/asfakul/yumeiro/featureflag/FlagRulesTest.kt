/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.featureflag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlagRulesTest {
    private data class F(override val key: String, override val default: Boolean) : FlagKey
    private data class Feat(override val flagKeys: List<String>) : KillSwitchFeature

    private val a = F("a", true)
    private val b = F("b", false)
    private val withA = Feat(listOf("a"))
    private val withB = Feat(listOf("b"))
    private val none = Feat(emptyList())
    private val all = listOf(withA, withB, none)

    @Test fun nothingSavedUsesDefault() {
        assertTrue(FlagRules.resolve(a, null, emptySet()))
        assertFalse(FlagRules.resolve(b, null, emptySet()))
    }

    @Test fun savedValueWins() {
        assertFalse(FlagRules.resolve(a, false, emptySet()))
        assertTrue(FlagRules.resolve(b, true, emptySet()))
    }

    @Test fun blockedAlwaysReadsFalse() {
        assertFalse(FlagRules.resolve(a, true, setOf("a")))
        assertFalse(FlagRules.resolve(a, null, setOf("a")))
    }

    @Test fun offFeatureBlocksOnlyItsFlags() {
        assertEquals(setOf("a"), FlagRules.blockedKeys(all, setOf(withA), safeMode = false))
        assertEquals(emptySet<String>(), FlagRules.blockedKeys(all, emptySet(), safeMode = false))
    }

    @Test fun safeModeBlocksEverySwitchableFeature() {
        assertEquals(setOf("a", "b"), FlagRules.blockedKeys(all, emptySet(), safeMode = true))
    }

    @Test fun featureWithoutFlagsIsNotSwitchable() {
        assertFalse(none.switchable)
        assertTrue(withA.switchable)
    }
}
