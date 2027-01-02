/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.performance

import org.junit.Assert.assertEquals
import org.junit.Test

/** Restructure P2-7: the poster cache size moved here from `:app`; 2 % of free space, between 64 MB and 512 MB. */
class ImageCacheSizeTest {
    private val mb = 1024L * 1024

    @Test fun twoPercentOfFreeSpaceBetweenTheBounds() {
        assertEquals(64 * mb, ImageCacheSize.pick(0))
        assertEquals(64 * mb, ImageCacheSize.pick(64 * mb * 50 - 50))
        assertEquals(64 * mb, ImageCacheSize.pick(64 * mb * 50))
        assertEquals(100 * mb, ImageCacheSize.pick(100 * mb * 50))
        assertEquals(512 * mb, ImageCacheSize.pick(512 * mb * 50))
        assertEquals(512 * mb, ImageCacheSize.pick(512 * mb * 50 + 50))
        assertEquals(512 * mb, ImageCacheSize.pick(1L shl 40))
    }
}
