/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.designsystem

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Restructure P1-4: the "compact corners" rule, moved unchanged from the app's `UiScale.corner` (F12). Radii above 8 dp
 * are trimmed by about a fifth (10→8, 12→9, 14→11, 16→12, 18→14, 20→16, 24→19, 28→22); 8 dp and smaller stay. Pure.
 * Whether compact is on is the user's setting and stays in the app.
 */
object CornerScale {
    const val FACTOR = 0.78f
    const val FLOOR = 8f

    /** A corner radius in dp as drawn. */
    fun corner(r: Float, compact: Boolean): Float =
        if (!compact || r <= FLOOR) r else max(FLOOR, (r * FACTOR).roundToInt().toFloat())
}
