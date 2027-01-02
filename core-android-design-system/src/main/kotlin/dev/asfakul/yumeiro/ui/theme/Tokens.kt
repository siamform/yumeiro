/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.asfakul.yumeiro.designsystem.Motion
import dev.asfakul.yumeiro.designsystem.YumeTokens

/**
 * "Tsuki no Michi" (月の道, the moon's path on water) — the design tokens of the redesigned
 * Yumeiro. Colours are NOT defined here: they stay in [Palettes] exactly as before (Tsuki Night,
 * Washi Day, Afterglow, the time-of-day moods, Dynamic and AMOLED). These tokens only describe
 * rhythm, shape, depth and motion so every screen speaks the same language.
 *
 * Restructure P1-4: the values live in `:core-android-design-system` ([YumeTokens], [Motion]), unchanged. This object
 * keeps the names screens use and applies the user's compact-corner setting ([UiScale]) to the radii.
 */
@Immutable
object Yume {
    // ---- Spacing (4dp grid) -----------------------------------------------------------------
    val space2 = YumeTokens.Space.s2
    val space4 = YumeTokens.Space.s4
    val space6 = YumeTokens.Space.s6
    val space8 = YumeTokens.Space.s8
    val space12 = YumeTokens.Space.s12
    val space16 = YumeTokens.Space.s16
    val space20 = YumeTokens.Space.s20
    val space24 = YumeTokens.Space.s24
    val space32 = YumeTokens.Space.s32
    /** Page side margin used by every tab and sub-page. */
    val gutter = YumeTokens.Space.gutter
    /** Gap between two sections of a page. */
    val sectionGap = YumeTokens.Space.sectionGap

    // ---- Touch -------------------------------------------------------------------------------
    /** Minimum touch target (Android accessibility guidance: 48×48dp). */
    val touch = YumeTokens.touch

    // ---- Shape scale ---------------------------------------------------------------------------
    // Fewer, intentional radii instead of the 6–36dp mix the old screens used.
    val radiusXs = YumeTokens.Radius.XS.dp // badges, track artwork in dense lists (never trimmed)
    val radiusSm: Dp get() = UiScale.cornerDp(YumeTokens.Radius.SM) // list artwork, small chips
    val radiusMd: Dp get() = UiScale.cornerDp(YumeTokens.Radius.MD) // cards, tiles, panels
    val radiusLg: Dp get() = UiScale.cornerDp(YumeTokens.Radius.LG) // the dock, sheets, hero panels
    val radiusXl: Dp get() = UiScale.cornerDp(YumeTokens.Radius.XL) // dialogs, Now Playing artwork

    val shapeXs = RoundedCornerShape(radiusXs)
    val shapeSm get() = yuRound(YumeTokens.Radius.SM)
    val shapeMd get() = yuRound(YumeTokens.Radius.MD)
    val shapeLg get() = yuRound(YumeTokens.Radius.LG)
    val shapeXl get() = yuRound(YumeTokens.Radius.XL)
    val shapeSheet get() = RoundedCornerShape(topStart = radiusXl, topEnd = radiusXl)

    // ---- Depth ---------------------------------------------------------------------------------
    // Depth comes from tone (ink → lifted ink) and one gold hairline, not from heavy shadows.
    val elevationDock = YumeTokens.elevationDock
    val elevationDialog = YumeTokens.elevationDialog

    /** Width of the gold "moon path" stroke used for selection and progress. */
    val moonStroke = YumeTokens.moonStroke

    // ---- Motion --------------------------------------------------------------------------------
    /** Calm, slightly springy movement for selection indicators and panels. */
    fun <T> settle(): FiniteAnimationSpec<T> = Motion.settle()
    /** Quick response for presses and small state flips. */
    fun <T> quick(): FiniteAnimationSpec<T> = Motion.quick()
    val settleOffset: FiniteAnimationSpec<IntOffset> = Motion.settleOffset
}
