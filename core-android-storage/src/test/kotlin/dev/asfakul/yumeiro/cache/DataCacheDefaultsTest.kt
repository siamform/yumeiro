/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Restructure P2-7: DataCache in `:core-android-storage`. What holds without a `Context` (plain JUnit): the folder name
 * (the disk layout users' caches are in), the hook defaults when `:app` has not set them, and that nothing fails or
 * writes before [DataCache.init]. The behaviour with files is tested in `:app` under Robolectric.
 */
class DataCacheDefaultsTest {
    @Test fun theFolderNameIsUnchanged() {
        assertEquals("data_cache", DataCache.DIR)
    }

    @Test fun withoutTheAppHooksTheCacheUsesTheNormalBudgetAndNoCookieClear() {
        assertFalse(DataCache.isLowEnd())
        assertNull(DataCache.cookieClearer)
    }

    @Test fun beforeInitNothingIsReadOrWritten() {
        assertNull(DataCache.fileFor("home", "k"))
        DataCache.write("home", "k", "v")
        assertNull("write without a folder keeps nothing, not even in memory", DataCache.read("home", "k"))
        assertEquals(0L, DataCache.memoryCharsForTests())
        assertNull(DataCache.ageOf("home", "k"))
        assertEquals(0L, DataCache.bytesUsed())
        assertEquals(0L, DataCache.purge(keepMs = 1, maxBytes = 1, now = 0))
    }
}
