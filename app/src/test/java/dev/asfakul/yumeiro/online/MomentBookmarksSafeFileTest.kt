/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.data.SafeJsonFile
import dev.asfakul.yumeiro.profiles.Profiles
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ON-07 (prompt 031): a damaged `moments.json` loaded as an empty list, and the next saved moment wrote over every
 * old one. Now it goes through SafeJsonFile like the online history and bookmarks: the damaged file is kept as `.bad`
 * and a leftover `.tmp` from an interrupted save is used.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MomentBookmarksSafeFileTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val file get() = Profiles.file(context, "moments.json")
    private val saved =
        """[{"id":"m1","api":"Site","url":"https://site.example/t","title":"Title","v":"","data":"ep1","i":0,"s":1,"e":1,"pos":754000,"at":1}]"""

    private fun clean() {
        listOf(file, SafeJsonFile.tmpOf(file), SafeJsonFile.badOf(file)).forEach { it.delete() }
        MomentBookmarks.resetForTests()
    }

    @Before fun setUp() = clean()
    @After fun tearDown() = clean()

    @Test fun aDamagedFileIsKeptAsBad() {
        file.parentFile?.mkdirs()
        val damaged = saved.dropLast(8) // cut mid-write
        file.writeText(damaged)
        MomentBookmarks.ensureLoaded(context)
        assertTrue("nothing loads from a damaged file", MomentBookmarks.items.value.isEmpty())
        assertTrue("the damaged copy is kept", SafeJsonFile.badOf(file).isFile)
        assertEquals(damaged, SafeJsonFile.badOf(file).readText())
    }

    @Test fun aLeftoverTmpFromAnInterruptedSaveIsUsed() {
        file.parentFile?.mkdirs()
        file.writeText("[{")
        SafeJsonFile.tmpOf(file).writeText(saved)
        MomentBookmarks.ensureLoaded(context)
        val m = MomentBookmarks.items.value.single()
        assertEquals("m1", m.id)
        assertEquals(754000L, m.positionMs)
    }

    @Test fun aGoodFileStillLoads() {
        file.parentFile?.mkdirs()
        file.writeText(saved)
        MomentBookmarks.ensureLoaded(context)
        assertEquals("S01E01 - 12:34", MomentBookmarks.line(MomentBookmarks.items.value.single()).substringBeforeLast(" - "))
    }
}
