/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.designsystem

import androidx.compose.ui.unit.dp

/**
 * Restructure P1-4 (rebuild ADR-0005): the design tokens of Yumeiro's "Tsuki no Michi" design, extracted unchanged from
 * the app's `ui/theme` (`Tokens.kt` `Yume`, `Theme.kt` `MTPlayerShapes`). They describe rhythm, shape and depth;
 * colours stay in the app's `Palettes` for now (see README). The app's `Yume` object reads these values.
 */
object YumeTokens {
    /** Spacing on a 4 dp grid. */
    object Space {
        val s2 = 2.dp
        val s4 = 4.dp
        val s6 = 6.dp
        val s8 = 8.dp
        val s12 = 12.dp
        val s16 = 16.dp
        val s20 = 20.dp
        val s24 = 24.dp
        val s32 = 32.dp

        /** Page side margin used by every tab and sub-page. */
        val gutter = 16.dp

        /** Gap between two sections of a page. */
        val sectionGap = 24.dp
    }

    /** Minimum touch target (Android accessibility guidance: 48×48 dp). */
    val touch = 48.dp

    /**
     * Corner radii in dp before the compact trim ([CornerScale]). [XS] is never trimmed; the others are drawn through
     * the user's "compact corners" setting.
     */
    object Radius {
        const val XS = 6 // badges, track artwork in dense lists
        const val SM = 10 // list artwork, small chips
        const val MD = 16 // cards, tiles, panels
        const val LG = 22 // the dock, sheets, hero panels
        const val XL = 28 // dialogs, Now Playing artwork
    }

    /** The Material 3 shape scale (`MaterialTheme.shapes`) in dp, before the compact trim. */
    object MaterialShape {
        const val EXTRA_SMALL = 10
        const val SMALL = 12
        const val MEDIUM = 18
        const val LARGE = 24
        const val EXTRA_LARGE = 28
    }

    // Depth comes from tone (ink → lifted ink) and one gold hairline, not from heavy shadows.
    val elevationDock = 8.dp
    val elevationDialog = 14.dp

    /** Width of the gold "moon path" stroke used for selection and progress. */
    val moonStroke = 3.dp
}
