/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cache

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.DeviceClass
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

/**
 * Restructure P2-7: DataCache moved to `:core-android-storage`, which cannot see `:app`. MTApplication hands over the
 * two facts it used ([DataCache.isLowEnd], [DataCache.cookieClearer]) before [DataCache.init]. This checks the
 * hand-over, that the module uses the hooks, and that the disk layout users' caches are in did not change.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DataCacheModuleWiringTest {
    private lateinit var app: Context
    private val day = 86_400_000L
    private val wiredLowEnd = DataCache.isLowEnd
    private val wiredClearer = DataCache.cookieClearer

    private fun file(vararg paths: String) = paths.map(::File).first { it.isFile }.readText()

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        DataCache.init(app); DataCache.clearAll()
        DataCache.Settings.set(enabled = true, freshHours = 6, keepDays = 7, cookieDays = 30, maxMb = 128)
    }

    @After fun tearDown() {
        DataCache.isLowEnd = wiredLowEnd
        DataCache.cookieClearer = wiredClearer
        DataCache.memoryBudgetOverride = null
        DataCache.clearAll()
    }

    @Test fun theAppSetsBothHooksOnceBeforeInit() {
        val src = file("src/main/java/dev/asfakul/yumeiro/MTApplication.kt", "app/src/main/java/dev/asfakul/yumeiro/MTApplication.kt")
        val low = "dev.asfakul.yumeiro.cache.DataCache.isLowEnd = { DeviceClass.lowEnd }"
        // ST-02 (prompt 031): clearCookies takes the app context, so the hook is a lambda now.
        val clear = "dev.asfakul.yumeiro.cache.DataCache.cookieClearer = { dev.asfakul.yumeiro.backup.ResetCenter.clearCookies(this) }"
        val init = src.indexOf("dev.asfakul.yumeiro.cache.DataCache.init(this)")
        assertTrue("DataCache.init is in onCreate", init > 0)
        for (wire in listOf(low, clear)) {
            assertEquals("one hand-over: $wire", 1, src.split(wire).size - 1)
            assertTrue("set before init: $wire", src.indexOf(wire) in 1 until init)
        }
        assertNotNull("set in this process", DataCache.cookieClearer)
        assertEquals(DeviceClass.lowEnd, DataCache.isLowEnd())
    }

    @Test fun theModuleReachesTheAppOnlyThroughTheHooks() {
        val module = file(
            "../core-android-storage/src/main/kotlin/dev/asfakul/yumeiro/cache/DataCache.kt",
            "core-android-storage/src/main/kotlin/dev/asfakul/yumeiro/cache/DataCache.kt",
        )
        assertEquals("no :app root-package reference", -1, module.indexOf("dev.asfakul.yumeiro.DeviceClass"))
        assertEquals("no backup reference", -1, module.indexOf("dev.asfakul.yumeiro.backup"))
        assertEquals(-1, module.indexOf("ResetCenter.clearCookies("))
        assertTrue(module.contains("if (isLowEnd()) 2_000_000L else 6_000_000L"))
        assertTrue(module.contains("val clear = cookieClearer"))
    }

    @Test fun theMemoryBudgetFollowsTheLowEndHook() {
        val page = "x".repeat(600_000) // above a quarter of the low-end budget (2 M), below a quarter of 6 M
        DataCache.isLowEnd = { true }
        DataCache.write("feed", "a", page)
        assertEquals("low-end: too big to keep in memory", 0L, DataCache.memoryCharsForTests())
        DataCache.clearAll()
        DataCache.isLowEnd = { false }
        DataCache.write("feed", "a", page)
        assertEquals("normal: kept in memory", 600_000L, DataCache.memoryCharsForTests())
    }

    @Test fun theDueCookieClearCallsTheHook() {
        var calls = 0
        DataCache.cookieClearer = { calls++ }
        val t0 = System.currentTimeMillis() - 6 * day
        DataCache.Settings.set(cookieDays = 7)
        DataCache.Settings.lastCookieClear = t0
        DataCache.runJanitor(app, now = t0 + 6 * day)
        assertEquals("not due yet", 0, calls)
        DataCache.runJanitor(app, now = t0 + 8 * day)
        assertEquals("due: cleared once", 1, calls)
        assertEquals(t0 + 8 * day, DataCache.Settings.lastCookieClear)
    }

    @Test fun theDiskLayoutIsUnchanged() {
        val key = "home|Some Api|https://example.org|"
        DataCache.write("home-1", key, "{\"v\":1}")
        val sha = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        // The layout under the cache root: DataCache keeps the root of its first init for the JVM's life, and each
        // Robolectric test has its own cacheDir, so the absolute path is not compared (CI run 53127809431).
        val actual = DataCache.fileFor("home-1", key)!!
        assertEquals("$sha.json", actual.name)
        assertEquals("home1", actual.parentFile!!.name)
        assertEquals("data_cache", actual.parentFile!!.parentFile!!.name)
        assertEquals(DataCache.DIR, actual.parentFile!!.parentFile!!.name)
        assertTrue(actual.isFile)
        assertEquals("$key\n{\"v\":1}", actual.readText())
    }
}
