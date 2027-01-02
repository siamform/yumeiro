/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.manga

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * SO-32: `release()` (reader closed, `onTrimMemory`) closed the engine while a page was being read under the lock.
 * Now a running call keeps its engine until it ends; the engine is closed right after, and an idle one at once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MangaTranslateReleaseTest {
    private lateinit var c: Context
    private val inOcr = CountDownLatch(1)
    private val go = CountDownLatch(1)
    private val closed = AtomicInteger()
    private val closedWhileReading = AtomicInteger()
    @Volatile private var reading = false

    private inner class Slow : MangaTlEngine {
        override fun ocr(bitmap: Bitmap, src: MangaTlPlan.Src, quality: MangaTranslate.Quality): List<MangaTlPlan.Box> {
            reading = true
            inOcr.countDown()
            go.await(10, TimeUnit.SECONDS)
            reading = false
            return listOf(MangaTlPlan.Box(10, 10, 210, 110, "こんにちは"))
        }
        override fun ready(from: String, dst: String) = true
        override fun prepare(from: String, dst: String, wifiOnly: Boolean) = Unit
        override fun translate(texts: List<String>, from: String, dst: String) = texts.map { "Hello" }
        override fun close() { if (reading) closedWhileReading.incrementAndGet(); closed.incrementAndGet() }
    }

    @Before fun setUp() {
        c = ApplicationProvider.getApplicationContext()
        MangaTranslate.release(); MangaTranslate.clear(c)
        MangaTranslate.engineFactory = { Slow() }
    }

    @After fun tearDown() {
        go.countDown()
        MangaTranslate.release(); MangaTranslate.clear(c)
        MangaTranslate.engineFactory = { MlKitTlEngine(it.applicationContext) }
    }

    @Test fun aRunningPageKeepsItsEngineUntilItEnds() {
        val s = MangaTranslate.Settings(true, "ja", "en", false)
        val strip = Bitmap.createBitmap(400, 500, Bitmap.Config.ARGB_8888)
        val worker = Thread { runBlocking { MangaTranslate.page(c, "src|so32|0", listOf(strip), s) } }
        worker.start()
        assertTrue("the page started reading", inOcr.await(10, TimeUnit.SECONDS))
        MangaTranslate.release()
        assertEquals("not closed under the running call", 0, closed.get())
        go.countDown()
        worker.join(10_000)
        val until = System.currentTimeMillis() + 10_000
        while (closed.get() == 0 && System.currentTimeMillis() < until) Thread.sleep(20)
        assertEquals("closed once the call ended", 1, closed.get())
        assertEquals(0, closedWhileReading.get())
    }

    @Test fun anIdleEngineClosesAtOnce() = runBlocking {
        MangaTranslate.engineFactory = { object : MangaTlEngine by Slow() { override fun close() { closed.incrementAndGet() } } }
        MangaTranslate.texts(c, listOf("a"), "ja", "en", false)
        MangaTranslate.release()
        assertEquals(1, closed.get())
    }
}
