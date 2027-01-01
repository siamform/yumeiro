/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Restructure P2-9d-1: the low-end rule moved unchanged from `:app` (Round 13). Each trigger alone makes a device
 * low-end, at its exact edge; a value of 0 (unknown) never does. The app's `Round13LogicTest.low_end_devices` keeps its
 * four cases.
 */
class DeviceClassTest {
    private val gb8 = 8_000_000_000L

    @Test fun aGoDeviceIsLowEnd() = assertTrue(DeviceClass.isLowEnd(true, 512, gb8, 8))

    @Test fun theHeapClassEdgeIs192Mb() {
        assertTrue(DeviceClass.isLowEnd(false, 192, gb8, 8))
        assertFalse(DeviceClass.isLowEnd(false, 193, gb8, 8))
        assertTrue(DeviceClass.isLowEnd(false, 1, gb8, 8))
    }

    @Test fun theRamEdgeIs3Gib() {
        assertTrue(DeviceClass.isLowEnd(false, 512, 3_221_225_472L, 8))
        assertFalse(DeviceClass.isLowEnd(false, 512, 3_221_225_473L, 8))
    }

    @Test fun theCoreEdgeIsFour() {
        assertTrue(DeviceClass.isLowEnd(false, 512, gb8, 4))
        assertFalse(DeviceClass.isLowEnd(false, 512, gb8, 5))
    }

    @Test fun unknownValuesAreNotLowEnd() = assertFalse(DeviceClass.isLowEnd(false, 0, 0L, 0))

    @Test fun itStartsAsNotLowEnd() = assertFalse(DeviceClass.lowEnd)
}
