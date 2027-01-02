/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.asfakul.yumeiro.designsystem.TypeToken.Face.BODY
import dev.asfakul.yumeiro.designsystem.TypeToken.Face.HEADING
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Restructure P1-4: the tokens are the values v2.7.3 shipped in `ui/theme` (Tokens.kt, Theme.kt, Type.kt, UiScale.kt at
 * siamform/yumeiro@14762371). A change here is a visible design change, not a refactor.
 */
class DesignTokensTest {
    @Test fun spacingTouchDepth() {
        with(YumeTokens.Space) {
            assertEquals(listOf(2, 4, 6, 8, 12, 16, 20, 24, 32).map { it.dp }, listOf(s2, s4, s6, s8, s12, s16, s20, s24, s32))
            assertEquals(16.dp, gutter)
            assertEquals(24.dp, sectionGap)
        }
        assertEquals(48.dp, YumeTokens.touch)
        assertEquals(8.dp, YumeTokens.elevationDock)
        assertEquals(14.dp, YumeTokens.elevationDialog)
        assertEquals(3.dp, YumeTokens.moonStroke)
    }

    @Test fun radiiAndMaterialShapes() {
        with(YumeTokens.Radius) { assertEquals(listOf(6, 10, 16, 22, 28), listOf(XS, SM, MD, LG, XL)) }
        with(YumeTokens.MaterialShape) { assertEquals(listOf(10, 12, 18, 24, 28), listOf(EXTRA_SMALL, SMALL, MEDIUM, LARGE, EXTRA_LARGE)) }
    }

    @Test fun compactCornersTable() {
        // The table in UiScale's KDoc (F12): 10→8, 12→9, 14→11, 16→12, 18→14, 20→16, 24→19, 28→22.
        val expected = mapOf(10 to 8, 12 to 9, 14 to 11, 16 to 12, 18 to 14, 20 to 16, 22 to 17, 24 to 19, 28 to 22)
        for ((r, c) in expected) assertEquals("compact $r", c.toFloat(), CornerScale.corner(r.toFloat(), true))
        for (r in 0..8) assertEquals("small $r stays", r.toFloat(), CornerScale.corner(r.toFloat(), true))
        for (r in listOf(0, 6, 10, 16, 28, 64)) assertEquals("standard $r", r.toFloat(), CornerScale.corner(r.toFloat(), false))
        // Just above the floor: 9 × 0.78 = 7.02 rounds to 7, and the floor keeps it at 8.
        assertEquals(8f, CornerScale.corner(9f, true))
    }

    @Test fun motion() {
        val settle = Motion.settle<Float>() as SpringSpec<Float>
        assertEquals(0.82f, settle.dampingRatio)
        assertEquals(Spring.StiffnessMediumLow, settle.stiffness)
        val quick = Motion.quick<Float>() as SpringSpec<Float>
        assertEquals(1f, quick.dampingRatio)
        assertEquals(Spring.StiffnessMedium, quick.stiffness)
        val offset = Motion.settleOffset as SpringSpec<*>
        assertEquals(0.86f, offset.dampingRatio)
        assertEquals(Spring.StiffnessMediumLow, offset.stiffness)
    }

    @Test fun typeScale() {
        fun t(face: TypeToken.Face, size: Int, line: Int, w: FontWeight, tr: Float = 0f) = TypeToken(face, size, line, w, tr)
        with(TypeScale) {
            assertEquals(t(BODY, 24, 30, FontWeight.ExtraBold, -0.02f), display)
            assertEquals(t(BODY, 11, 15, FontWeight.Bold, 0.08f), overline)
            assertEquals(t(HEADING, 15, 20, FontWeight.SemiBold, -0.01f), sectionTitle)
            assertEquals(t(HEADING, 20, 26, FontWeight.SemiBold, -0.02f), pageTitle)
            assertEquals(t(HEADING, 18, 23, FontWeight.SemiBold, -0.02f), pageTitleCompact)
            assertEquals(t(HEADING, 24, 30, FontWeight.SemiBold, -0.02f), displaySmall)
            assertEquals(t(HEADING, 20, 26, FontWeight.SemiBold, -0.02f), headlineLarge)
            assertEquals(t(BODY, 19, 25, FontWeight.ExtraBold, -0.01f), headlineMedium)
            assertEquals(t(BODY, 17, 23, FontWeight.Bold, -0.01f), headlineSmall)
            assertEquals(t(BODY, 17, 23, FontWeight.ExtraBold, -0.01f), titleLarge)
            assertEquals(t(BODY, 14, 20, FontWeight.Bold), titleMedium)
            assertEquals(t(BODY, 13, 18, FontWeight.Bold), titleSmall)
            assertEquals(t(BODY, 15, 21, FontWeight.Medium), bodyLarge)
            assertEquals(t(BODY, 14, 20, FontWeight.Medium), bodyMedium)
            assertEquals(t(BODY, 12, 16, FontWeight.Medium), bodySmall)
            assertEquals(t(BODY, 13, 18, FontWeight.Bold), labelLarge)
            assertEquals(t(BODY, 12, 16, FontWeight.Bold, 0.02f), labelMedium)
            assertEquals(t(BODY, 11, 14, FontWeight.Bold, 0.06f), labelSmall)
        }
    }
}
