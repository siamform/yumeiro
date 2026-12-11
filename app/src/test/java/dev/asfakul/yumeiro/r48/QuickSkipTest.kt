/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.online.OnlineSettings
import dev.asfakul.yumeiro.ui.screens.online.quickSkipTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** r48 item 12: custom intro/outro skip length. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuickSkipTest {
    @Test fun seeksAheadByTheChosenLength() {
        assertEquals(95_000L, quickSkipTarget(10_000L, 1_400_000L, 85_000L))
        assertEquals(130_000L, quickSkipTarget(10_000L, 0L, 120_000L)) // live / unknown length still skips
    }

    @Test fun neverSkipsPastTheEndOrWhenOff() {
        assertNull(quickSkipTarget(1_350_000L, 1_400_000L, 85_000L))
        assertNull(quickSkipTarget(10_000L, 1_400_000L, 0L))
    }

    @Test fun defaultIsTheCommonOpeningLength() {
        assertEquals(85, OnlineSettings.QUICK_SKIP_DEFAULT)
        assertTrue(OnlineSettings.QUICK_SKIP_CHOICES.containsAll(listOf(0, 30, 60, 85, 90, 120)))
    }
}
