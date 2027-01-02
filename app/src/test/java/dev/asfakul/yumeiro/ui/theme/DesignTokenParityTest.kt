/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Restructure P1-4: after the tokens moved to `:core-android-design-system`, the app's theme objects are exactly what
 * v2.7.3 built from literals (siamform/yumeiro@14762371, ui/theme). The literals below are that "before" snapshot.
 */
class DesignTokenParityTest {
    private fun st(f: FontFamily, size: Int, line: Int, w: FontWeight, tr: Float = 0f) =
        TextStyle(fontFamily = f, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = tr.em)
    private fun u(size: Int, line: Int, w: FontWeight, tr: Float = 0f) = st(DisplayFace, size, line, w, tr)
    private fun s(size: Int, line: Int, w: FontWeight, tr: Float = 0f) = st(Manrope, size, line, w, tr)

    @Test fun textStylesAreUnchanged() {
        assertEquals(s(24, 30, FontWeight.ExtraBold, -0.02f), DisplayStyle)
        assertEquals(s(11, 15, FontWeight.Bold, 0.08f), OverlineStyle)
        assertEquals(u(15, 20, FontWeight.SemiBold, -0.01f), SectionTitleStyle)
        assertEquals(u(20, 26, FontWeight.SemiBold, -0.02f), PageTitleStyle)
        assertEquals(u(18, 23, FontWeight.SemiBold, -0.02f), PageTitleCompactStyle)
    }

    @Test fun materialTypographyIsUnchanged() {
        val t = Typography
        assertEquals(u(24, 30, FontWeight.SemiBold, -0.02f), t.displaySmall)
        assertEquals(u(20, 26, FontWeight.SemiBold, -0.02f), t.headlineLarge)
        assertEquals(s(19, 25, FontWeight.ExtraBold, -0.01f), t.headlineMedium)
        assertEquals(s(17, 23, FontWeight.Bold, -0.01f), t.headlineSmall)
        assertEquals(s(17, 23, FontWeight.ExtraBold, -0.01f), t.titleLarge)
        assertEquals(s(14, 20, FontWeight.Bold), t.titleMedium)
        assertEquals(s(13, 18, FontWeight.Bold), t.titleSmall)
        assertEquals(s(15, 21, FontWeight.Medium), t.bodyLarge)
        assertEquals(s(14, 20, FontWeight.Medium), t.bodyMedium)
        assertEquals(s(12, 16, FontWeight.Medium), t.bodySmall)
        assertEquals(s(13, 18, FontWeight.Bold), t.labelLarge)
        assertEquals(s(12, 16, FontWeight.Bold, 0.02f), t.labelMedium)
        assertEquals(s(11, 14, FontWeight.Bold, 0.06f), t.labelSmall)
    }

    @Test fun shapeScalesAreUnchanged() {
        assertEquals(
            Shapes(RoundedCornerShape(10.dp), RoundedCornerShape(12.dp), RoundedCornerShape(18.dp), RoundedCornerShape(24.dp), RoundedCornerShape(28.dp)),
            MTPlayerShapes,
        )
        assertEquals(
            Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(9.dp), RoundedCornerShape(14.dp), RoundedCornerShape(19.dp), RoundedCornerShape(22.dp)),
            MTPlayerCompactShapes,
        )
    }

    @Test fun yumeTokensAreUnchanged() {
        assertEquals(listOf(2, 4, 6, 8, 12, 16, 20, 24, 32).map { it.dp }, with(Yume) { listOf(space2, space4, space6, space8, space12, space16, space20, space24, space32) })
        assertEquals(16.dp, Yume.gutter)
        assertEquals(24.dp, Yume.sectionGap)
        assertEquals(48.dp, Yume.touch)
        assertEquals(6.dp, Yume.radiusXs)
        assertEquals(RoundedCornerShape(6.dp), Yume.shapeXs)
        assertEquals(8.dp, Yume.elevationDock)
        assertEquals(14.dp, Yume.elevationDialog)
        assertEquals(3.dp, Yume.moonStroke)
        // Scaled radii follow the compact switch exactly as before (UiScale.cornerDp of 10 / 16 / 22 / 28).
        assertEquals(listOf(10, 16, 22, 28).map { UiScale.cornerDp(it) }, listOf(Yume.radiusSm, Yume.radiusMd, Yume.radiusLg, Yume.radiusXl))
        assertEquals(listOf(10, 16, 22, 28).map { yuRound(it) }, listOf(Yume.shapeSm, Yume.shapeMd, Yume.shapeLg, Yume.shapeXl))
        val settle = Yume.settle<Float>() as SpringSpec<Float>
        assertEquals(0.82f, settle.dampingRatio, 0f)
        assertEquals(Spring.StiffnessMediumLow, settle.stiffness, 0f)
        val quick = Yume.quick<Float>() as SpringSpec<Float>
        assertEquals(1f, quick.dampingRatio, 0f)
        assertEquals(Spring.StiffnessMedium, quick.stiffness, 0f)
        val offset = Yume.settleOffset as SpringSpec<*>
        assertEquals(0.86f, offset.dampingRatio, 0f)
        assertEquals(Spring.StiffnessMediumLow, offset.stiffness, 0f)
    }
}
