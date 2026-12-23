/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r65

import dev.asfakul.yumeiro.youtube.music.SongCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 22-Dec item 17: a cached song lasts 15 days after its last play. */
class SongCacheRetentionTest {
    private val day = 24L * 60 * 60 * 1000

    @Test fun fifteenDaysAfterTheLastPlay() {
        val now = 100 * day
        assertFalse(SongCache.expired(now - 14 * day, now))
        assertFalse(SongCache.expired(now - 15 * day + 1, now))
        assertTrue(SongCache.expired(now - 15 * day, now))
        assertTrue(SongCache.expired(now - 40 * day, now))
        assertFalse("no play time yet = not expired (it gets its 15 days)", SongCache.expired(0, now))
    }

    @Test fun sizeLabels() {
        assertEquals("0 KB", SongCache.label(0))
        assertEquals("1 KB", SongCache.label(10))
        assertEquals("500 KB", SongCache.label(500 * 1024))
        assertEquals("3.5 MB", SongCache.label(3_670_016))
    }
}
