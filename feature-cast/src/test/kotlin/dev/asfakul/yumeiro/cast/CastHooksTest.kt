/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cast

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Restructure P2-13: CastSupport is in `:feature-cast` and cannot call `:app`'s SubtitleArchive.decode, so the app sets
 * [CastSupport.decodeText]. This keeps the hook honest: the subtitle bytes go through it, and until it is set the text
 * is read as UTF-8 without a BOM. No network or LAN address is needed (a non-SRT result is simply left out).
 */
@RunWith(RobolectricTestRunner::class)
class CastHooksTest {
    private val unwired = CastSupport.decodeText
    @After fun tearDown() { CastSupport.decodeText = unwired }

    @Test fun untilTheAppWiresItTextIsUtf8WithoutABom() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "こんにちは".toByteArray(Charsets.UTF_8)
        assertEquals("こんにちは", unwired(bytes))
    }

    @Test fun subtitleBytesGoThroughTheHook() {
        val f = File.createTempFile("cast-hook", ".srt").apply { writeBytes(byteArrayOf(0xC7.toByte(), 0xE4.toByte())); deleteOnExit() }
        val seen = ArrayList<ByteArray>()
        CastSupport.decodeText = { b -> seen += b; "not a subtitle" }
        val out = runBlocking { CastSupport.prepareSubtitles(org.robolectric.RuntimeEnvironment.getApplication(), listOf(CastSupport.Sub("ar", f.toURI().toString()))) }
        assertEquals("the hook decoded the file once", 1, seen.size)
        assertTrue("the file's bytes, unchanged", seen.single().contentEquals(byteArrayOf(0xC7.toByte(), 0xE4.toByte())))
        assertTrue("text that is not SRT is left out", out.isEmpty())
    }
}
