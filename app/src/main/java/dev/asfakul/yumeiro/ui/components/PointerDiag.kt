/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** r77 diagnostics (debug builds): logs the first moves of each gesture and whether they were consumed by then. */
fun Modifier.pointerDiag(tag: String): Modifier = if (!dev.asfakul.yumeiro.BuildConfig.DEBUG) this else this.pointerInput(tag) {
    awaitPointerEventScope {
        var n = 0
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Main)
            val c = e.changes.firstOrNull() ?: continue
            if (c.pressed && !c.previousPressed) n = 0
            if (n < 12 || !c.pressed) {
                android.util.Log.d("YuPtr", "$tag ${e.type} y=${c.position.y.toInt()} dy=${(c.position.y - c.previousPosition.y).toInt()} consumed=${c.isConsumed}")
            }
            n++
        }
    }
}
