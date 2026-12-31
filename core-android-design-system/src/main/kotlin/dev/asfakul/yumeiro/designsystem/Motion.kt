/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.designsystem

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset

/** Restructure P1-4: motion tokens, moved unchanged from the app's `Yume` (`settle`, `quick`, `settleOffset`). */
object Motion {
    const val SETTLE_DAMPING = 0.82f
    const val QUICK_DAMPING = 1f
    const val SETTLE_OFFSET_DAMPING = 0.86f

    /** Calm, slightly springy movement for selection indicators and panels. */
    fun <T> settle(): FiniteAnimationSpec<T> = spring(dampingRatio = SETTLE_DAMPING, stiffness = Spring.StiffnessMediumLow)

    /** Quick response for presses and small state flips. */
    fun <T> quick(): FiniteAnimationSpec<T> = spring(dampingRatio = QUICK_DAMPING, stiffness = Spring.StiffnessMedium)

    val settleOffset: FiniteAnimationSpec<IntOffset> = spring(dampingRatio = SETTLE_OFFSET_DAMPING, stiffness = Spring.StiffnessMediumLow)
}
