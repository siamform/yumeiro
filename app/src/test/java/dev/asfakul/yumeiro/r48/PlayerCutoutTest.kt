/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
import dev.asfakul.yumeiro.ui.screens.video.PlayerCutout
import org.junit.Assert.assertEquals
import org.junit.Test

/** r48 items 6/13: full screen uses the notch area; leaving it restores the window's mode. */
class PlayerCutoutTest {
    @Test fun fullscreenUsesShortEdges() = assertEquals(LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES, PlayerCutout.modeFor(true, LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT, null))
    @Test fun leavingRestoresTheSavedMode() = assertEquals(LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT, PlayerCutout.modeFor(false, LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES, LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT))
}
