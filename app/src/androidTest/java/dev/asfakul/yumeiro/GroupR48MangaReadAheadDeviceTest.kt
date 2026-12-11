/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.sources.SourceHub
import dev.asfakul.yumeiro.sources.manga.MangaChapter
import dev.asfakul.yumeiro.sources.manga.MangaDetails
import dev.asfakul.yumeiro.sources.manga.MangaImage
import dev.asfakul.yumeiro.sources.manga.MangaLibrary
import dev.asfakul.yumeiro.sources.manga.MangaListPage
import dev.asfakul.yumeiro.sources.manga.MangaPageRef
import dev.asfakul.yumeiro.sources.manga.MangaProvider
import dev.asfakul.yumeiro.ui.screens.manga.MangaReaderScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

/**
 * r48 (#91 comment: "manga reading is too laggy, it shuts down and loads slowly; in the browser it is smooth").
 * A test source with 24 tall webtoon pages (720 × 5000) where every image takes 600 ms to arrive, read in the strip.
 *  a: without scrolling, the next pages are downloaded while page 1 is read (they used to start only on screen),
 *     and each page is downloaded once.
 *  b: flinging through the whole chapter keeps the app alive and reaches the end; every page is downloaded once and
 *     no more than two pages are decoded at the same time.
 * Log tag YuR48MANGA: R48M_<x>_RESULT PASS.
 */
@RunWith(AndroidJUnit4::class)
@org.junit.FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
class GroupR48MangaReadAheadDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun log(s: String) = Log.i("YuR48MANGA", s)
    private fun shown(tag: String) = runCatching { compose.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    private val run = System.currentTimeMillis().toString(36)
    private val asked = ConcurrentHashMap<Int, AtomicInteger>()
    private val askedAt = ConcurrentHashMap<Int, Long>()
    private val pageBytes by lazy { png(720, 5_000) }
    private val provider = object : MangaProvider {
        override val id = "yu_r48_readahead"
        override val name = "R48 read-ahead test source"
        override val lang = "en"
        override val ecosystem = "test"
        override val nsfw = false
        override val supportsLatest = false
        override val baseUrl: String? = null
        override suspend fun popular(page: Int) = MangaListPage(emptyList(), false)
        override suspend fun latest(page: Int) = MangaListPage(emptyList(), false)
        override suspend fun search(query: String, page: Int) = MangaListPage(emptyList(), false)
        override suspend fun details(url: String) = MangaDetails(id, url, "R48", null)
        override suspend fun chapters(url: String) = listOf(MangaChapter("$url/1", "R48 Chapter 1", 1f))
        override suspend fun pages(chapterUrl: String) = (0 until PAGES).map { MangaPageRef(it, "$chapterUrl/p$it", "r48m-$run://$it") }
        override suspend fun image(page: MangaPageRef): MangaImage {
            asked.getOrPut(page.index) { AtomicInteger() }.incrementAndGet()
            askedAt.putIfAbsent(page.index, SystemClock.uptimeMillis())
            kotlinx.coroutines.delay(600)
            return MangaImage(pageBytes, "image/png")
        }
    }

    private fun png(w: Int, h: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
        fun chunk(type: String, data: ByteArray) {
            val len = data.size
            out.write(byteArrayOf((len ushr 24).toByte(), (len ushr 16).toByte(), (len ushr 8).toByte(), len.toByte()))
            val t = type.toByteArray(Charsets.US_ASCII)
            out.write(t); out.write(data)
            val crc = CRC32().apply { update(t); update(data) }.value
            out.write(byteArrayOf((crc ushr 24).toByte(), (crc ushr 16).toByte(), (crc ushr 8).toByte(), crc.toByte()))
        }
        val ihdr = ByteArrayOutputStream().apply {
            fun i32(v: Int) = write(byteArrayOf((v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte()))
            i32(w); i32(h); write(8); write(2); write(0); write(0); write(0)
        }.toByteArray()
        chunk("IHDR", ihdr)
        val idat = ByteArrayOutputStream()
        DeflaterOutputStream(idat).use { d -> for (y in 0 until h) { val row = ByteArray(1 + w * 3); val c = (y / 40 % 2) * 120 + 60; for (x in 1 until row.size) row[x] = c.toByte(); d.write(row) } }
        chunk("IDAT", idat.toByteArray())
        chunk("IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun open() {
        ctx.getSharedPreferences("manga_reader", 0).edit().clear().putBoolean("vertical", true).commit()
        MangaLibrary.load(ctx)
        SourceHub.publishManga("yu_r48_readahead_bridge", listOf(provider))
        compose.setContent { FirstRun.AppBackground { Box(Modifier.fillMaxSize()) { MangaReaderScreen(provider.id, "r48m-$run://t", "R48 manga", "r48m-$run://t/1", "R48 Chapter 1", onBack = {}) } } }
        compose.waitUntil(60_000) { shown("reader_strip") && asked.isNotEmpty() }
    }

    @Test fun a_nextPagesAreDownloadedWhileThisOneIsRead() {
        open()
        val ok = runCatching { compose.waitUntil(8_000) { (1..4).all { asked.containsKey(it) } }; true }.getOrDefault(false)
        log("R48M_A asked=${asked.keys.sorted()} counts=${asked.values.map { it.get() }}")
        assertTrue("pages 2–5 were not downloaded ahead while page 1 is on screen (asked: ${asked.keys.sorted()})", ok)
        assertTrue("a page was downloaded twice: $asked", asked.values.all { it.get() == 1 })
        log("R48M_A_RESULT PASS")
    }

    @Test fun b_flingThroughTheChapter() {
        dev.asfakul.yumeiro.sources.manga.MangaPageLoad.resetPeak()
        open()
        val t0 = SystemClock.uptimeMillis()
        repeat(60) {
            if (shown("next_chapter") || asked.size >= PAGES && shown("reader_strip").not()) return@repeat
            compose.onNodeWithTag("reader_strip", true).performTouchInput {
                swipe(Offset(width * 0.5f, height * 0.85f), Offset(width * 0.5f, height * 0.1f), durationMillis = 80)
            }
            SystemClock.sleep(150)
        }
        compose.waitForIdle()
        val all = runCatching { compose.waitUntil(30_000) { asked.size == PAGES }; true }.getOrDefault(false)
        log("R48M_B asked=${asked.size} in ${SystemClock.uptimeMillis() - t0}ms counts>1=${asked.filter { it.value.get() > 1 }.keys}")
        assertTrue("reader still there", shown("reader_strip"))
        assertTrue("every page was asked for (${asked.size}/$PAGES)", all)
        assertTrue("a page was downloaded twice: ${asked.filter { it.value.get() > 1 }}", asked.values.all { it.get() == 1 })
        val peak = dev.asfakul.yumeiro.sources.manga.MangaPageLoad.peakDecodes
        assertTrue("decodes at once: $peak", peak in 1..dev.asfakul.yumeiro.sources.manga.MangaPageLoad.DECODES)
        log("R48M_B_RESULT PASS · peak decodes $peak")
    }

    companion object { const val PAGES = 24 }
}
