/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.online.download.RangeResume
import dev.asfakul.yumeiro.online.download.Segmented
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * r48 item 16: a download whose link expired and was replaced by a fresh link resumed from 0 %. With a fresh link to
 * the same file the saved part is resumed; a link to another file (other size) starts over. Real HTTP on 127.0.0.1.
 */
class ExpiredLinkResumeTest {
    private lateinit var server: ServerSocket
    private val served = AtomicLong()
    private val files = mapOf("/old" to ByteArray(1000) { (it % 97).toByte() }, "/fresh" to ByteArray(1000) { (it % 97).toByte() }, "/other" to ByteArray(1500) { (it % 13).toByte() })

    @Before fun start() {
        server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    s.use { sock ->
                        val r = sock.getInputStream().bufferedReader()
                        val first = r.readLine() ?: return@use
                        var range: String? = null
                        while (true) { val l = r.readLine() ?: break; if (l.isEmpty()) break; if (l.startsWith("Range:", true)) range = l.substringAfter(':').trim() }
                        val body = files[first.split(' ')[1]] ?: ByteArray(0)
                        val from = range?.removePrefix("bytes=")?.substringBefore('-')?.toLongOrNull()
                        val to = range?.substringAfter('-')?.toLongOrNull()?.coerceAtMost(body.size - 1L) ?: (body.size - 1L)
                        val out = sock.getOutputStream()
                        if (from != null) {
                            val part = body.copyOfRange(from.toInt(), to.toInt() + 1)
                            out.write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes $from-$to/${body.size}\r\nContent-Length: ${part.size}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(part); served.addAndGet(part.size.toLong())
                        } else {
                            out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            out.write(body); served.addAndGet(body.size.toLong())
                        }
                        out.flush()
                    }
                }
            }
        }
    }

    @After fun stop() { server.close() }

    private val base get() = "http://127.0.0.1:${server.localPort}"

    private fun partOf(name: String, have: Int): File {
        val f = File.createTempFile("r48dl", ".part"); f.deleteOnExit()
        f.writeBytes(files.getValue(name).copyOf(have))
        File(f.parentFile, f.name + ".size").writeText(files.getValue(name).size.toString())
        return f
    }

    @Test fun freshLinkToTheSameFileResumes() = runBlocking {
        val part = partOf("/old", 400)
        served.set(0)
        val n = Segmented(OkHttpClient(), 1).download("$base/fresh", emptyMap(), part) { _, _ -> }
        assertEquals(1000L, n)
        assertEquals("only the missing bytes came again", 600L, served.get() - probeBytes())
        assertArrayEquals(files.getValue("/fresh"), part.readBytes())
    }

    @Test fun linkToAnotherFileStartsOver() = runBlocking {
        val part = partOf("/old", 400)
        val n = Segmented(OkHttpClient(), 1).download("$base/other", emptyMap(), part) { _, _ -> }
        assertEquals(1500L, n)
        assertArrayEquals(files.getValue("/other"), part.readBytes())
    }

    @Test fun rangeDecisionChecksTheRecordedSize() {
        assertEquals(RangeResume.Action.APPEND, RangeResume.decide(400, 206, "bytes 400-999/1000", knownTotal = 1000))
        assertEquals(RangeResume.Action.RESTART, RangeResume.decide(400, 206, "bytes 400-1499/1500", knownTotal = 1000))
        assertEquals(RangeResume.Action.APPEND, RangeResume.decide(400, 206, "bytes 400-1499/1500", knownTotal = null))
    }

    /** The engine's 1-byte size probe (bytes=0-0) also reaches the server. */
    private fun probeBytes() = 1L
}
