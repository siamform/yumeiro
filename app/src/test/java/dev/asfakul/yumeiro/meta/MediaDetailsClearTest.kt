/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.meta

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.testing.SourceTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** MT-01 (prompt 031): "Clear cache" empties the saved media details too (before, nothing ever removed them). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaDetailsClearTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun clearSavedRemovesTheSavedDetails() {
        val dir = File(ctx.filesDir, "media-details").apply { mkdirs() }
        val body = """{"at":1,"d":null}"""
        File(dir, "0123456789abcdef0123456789abcdef.json").writeText(body)
        assertEquals(body.length.toLong(), MediaDetailService.clearSaved(ctx))
        assertFalse("saved details are gone", dir.exists())
        assertEquals(0L, MediaDetailService.clearSaved(ctx))
    }

    @Test fun clearCacheCallsIt() {
        val reset = SourceTree.kotlinFiles().single { it.name == "ResetCenter.kt" }.readText()
        val clearCache = reset.substringAfter("suspend fun clearCache(").substringBefore("\n    }\n")
        assertTrue("ResetCenter.clearCache must clear the saved media details", "MediaDetailService.clearSaved(c)" in clearCache)
    }
}
