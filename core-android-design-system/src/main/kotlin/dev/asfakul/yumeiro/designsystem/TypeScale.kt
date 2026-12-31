/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.designsystem

import androidx.compose.ui.text.font.FontWeight

/**
 * Restructure P1-4: the type scale ("夢色 editorial", r31c / r33 size audits), moved unchanged from the app's `Type.kt`.
 * A token is the numbers only; the app owns the bundled fonts and turns a token into a `TextStyle`.
 */
data class TypeToken(
    val face: Face,
    /** Font size in sp. */
    val size: Int,
    /** Line height in sp. */
    val line: Int,
    val weight: FontWeight,
    /** Letter spacing in em. */
    val tracking: Float = 0f,
) {
    enum class Face {
        /** The heading face: Unbounded, or Manrope in languages Unbounded can't draw (the app decides). */
        HEADING,

        /** The reading face: Manrope. */
        BODY,
    }
}

object TypeScale {
    private fun heading(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) = TypeToken(TypeToken.Face.HEADING, size, line, weight, tracking)
    private fun body(size: Int, line: Int, weight: FontWeight, tracking: Float = 0f) = TypeToken(TypeToken.Face.BODY, size, line, weight, tracking)

    /** Hero titles ("For You", artist names, big numbers). */
    val display = body(24, 30, FontWeight.ExtraBold, -0.02f)

    /** "NOW PLAYING", "CONTINUE LISTENING", section eyebrows. */
    val overline = body(11, 15, FontWeight.Bold, 0.08f)

    /** Section heading on Home and tab pages. */
    val sectionTitle = heading(15, 20, FontWeight.SemiBold, -0.01f)

    /** Page title in the top bar. */
    val pageTitle = heading(20, 26, FontWeight.SemiBold, -0.02f)
    val pageTitleCompact = heading(18, 23, FontWeight.SemiBold, -0.02f)

    // Material 3 roles (MaterialTheme.typography).
    val displaySmall = heading(24, 30, FontWeight.SemiBold, -0.02f)
    val headlineLarge = heading(20, 26, FontWeight.SemiBold, -0.02f)
    val headlineMedium = body(19, 25, FontWeight.ExtraBold, -0.01f)
    val headlineSmall = body(17, 23, FontWeight.Bold, -0.01f)
    val titleLarge = body(17, 23, FontWeight.ExtraBold, -0.01f)
    val titleMedium = body(14, 20, FontWeight.Bold)
    val titleSmall = body(13, 18, FontWeight.Bold)
    val bodyLarge = body(15, 21, FontWeight.Medium)
    val bodyMedium = body(14, 20, FontWeight.Medium)
    val bodySmall = body(12, 16, FontWeight.Medium)
    val labelLarge = body(13, 18, FontWeight.Bold)
    val labelMedium = body(12, 16, FontWeight.Bold, 0.02f)
    val labelSmall = body(11, 14, FontWeight.Bold, 0.06f)
}
