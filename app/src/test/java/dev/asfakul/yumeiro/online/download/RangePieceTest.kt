/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.download

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException

/**
 * BUG-024: a host that ignores `Range` answers 200 with the whole file. [RangePiece] must then give the asked piece
 * while it reads no more of the stream than the piece needs, and a 206 must start where it was asked to.
 */
class RangePieceTest {
    private val mb = 1024L * 1024

    private fun byteAt(i: Long) = (i % 251).toByte()
    private fun expected(start: Long, length: Int) = ByteArray(length) { byteAt(start + it) }

    /** A body of [size] patterned bytes that counts how much of it was read. */
    private class Counting(private val size: Long) : Source {
        var served = 0L
        override fun read(sink: Buffer, byteCount: Long): Long {
            if (served >= size) return -1
            val n = minOf(byteCount, size - served, 8192)
            for (i in 0 until n) sink.writeByte(((served + i) % 251).toInt())
            served += n
            return n
        }
        override fun timeout() = Timeout.NONE
        override fun close() {}
    }

    private fun response(code: Int, source: Source, contentRange: String? = null): Response =
        Response.Builder()
            .request(Request.Builder().url("https://cdn.example/film.ts").build())
            .protocol(Protocol.HTTP_1_1).code(code).message("x")
            .apply { contentRange?.let { header("Content-Range", it) } }
            .body(source.buffer().asResponseBody(null, -1))
            .build()

    private val server = MockWebServer()
    @After fun tearDown() { runCatching { server.close() } }

    @Test fun headerForEveryKindOfPiece() {
        assertEquals("bytes=100-199", RangePiece.header(100, 100))
        assertEquals("bytes=0-9", RangePiece.header(0, 10))
        assertEquals("bytes=500-", RangePiece.header(500, -1))
        assertNull(RangePiece.header(0, -1))
        assertNull(RangePiece.header(-1, -1))
    }

    @Test fun wholeFileAnswerGivesOnlyThePieceAndReadsNoFurther() {
        val body = Counting(50 * mb)
        val start = 20 * mb + 17
        val piece = RangePiece.read(response(200, body), start, 1024)
        assertArrayEquals(expected(start, 1024), piece)
        assertTrue("read ${body.served} of ${50 * mb}", body.served <= start + 1024 + 64 * 1024)
    }

    @Test fun wholeFileAnswerToAnOpenRangeSkipsToTheStart() {
        val piece = RangePiece.read(response(200, Counting(5000)), 4000, -1)
        assertArrayEquals(expected(4000, 1000), piece)
    }

    @Test fun pieceOutsideTheWholeFileFails() {
        try { RangePiece.read(response(200, Counting(1000)), 900, 200); fail("no error") } catch (e: IOException) {
            assertTrue(e.message.orEmpty(), e.message.orEmpty().contains("past the end"))
        }
        try { RangePiece.read(response(200, Counting(1000)), 2000, 10); fail("no error") } catch (_: IOException) { }
    }

    @Test fun partialAnswerIsReadUpToTheLength() {
        val body = Counting(10 * mb) // a 206 that sends more than asked
        val piece = RangePiece.read(response(206, body, "bytes 0-1023/99999"), 0, 1024)
        assertArrayEquals(expected(0, 1024), piece)
        assertTrue(body.served <= 1024 + 64 * 1024)
        assertEquals(300, RangePiece.read(response(206, Counting(300)), 0, 1024).size) // a shorter one as it came
    }

    @Test fun partialAnswerMustStartWhereItWasAsked() {
        try { RangePiece.read(response(206, Counting(1024), "bytes 0-1023/5000"), 1024, 1024); fail("no error") } catch (e: IOException) {
            assertTrue(e.message.orEmpty(), e.message.orEmpty().contains("asked for 1024"))
        }
    }

    @Test fun noRangeReadsTheWholeBodyAndErrorsStayHttpStatus() {
        assertEquals(3000, RangePiece.read(response(200, Counting(3000)), -1, -1).size)
        try { RangePiece.read(response(404, Counting(10)), 0, 10); fail("no error") } catch (e: HttpStatus) { assertEquals(404, e.code) }
    }

    @Test fun hostThatIgnoresRangeOverHttp() {
        val size = 3 * mb
        server.enqueue(MockResponse.Builder().code(200).body(Buffer().apply { for (i in 0 until size) writeByte((i % 251).toInt()) }).build())
        server.start()
        val start = 2 * mb + 5
        val request = Request.Builder().url(server.url("/film.ts")).header("Range", RangePiece.header(start, 4096)!!).build()
        val piece = OkHttpClient().newCall(request).execute().use { RangePiece.read(it, start, 4096) }
        assertArrayEquals(expected(start, 4096), piece)
        assertEquals("bytes=$start-${start + 4095}", server.takeRequest().headers["Range"])
    }

    @Test fun bothDownloadersUseTheSharedReader() {
        val hls = File("src/main/java/dev/asfakul/yumeiro/online/download/HlsDownloader.kt").readText()
        val grab = File("src/main/java/dev/asfakul/yumeiro/online/download/ForceGrab.kt").readText()
        assertTrue(hls.contains("RangePiece.read(r, if (ranged) start else -1, if (ranged) length else -1)"))
        assertFalse("the whole body is read before the 206 check again", hls.contains("val body = r.body.bytes()"))
        assertTrue(grab.contains("execute().use { r -> return RangePiece.read(r, p.start, p.length) }"))
    }
}
