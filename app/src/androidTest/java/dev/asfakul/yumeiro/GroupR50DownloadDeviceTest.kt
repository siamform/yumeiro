/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

package dev.asfakul.yumeiro

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.download.Segmented
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * r50 item 16 (owner: downloads are slow and start again from 0 %) on a device, with the app's own download engine
 * against a local server (real sockets, no live site):
 *  a) a download whose link expired and was replaced by a fresh link to the same file resumes the saved part with a
 *     Range request (only the missing bytes come again); a link to another file starts over;
 *  b) a host that throttles each connection is downloaded over several connections at once (faster than one).
 * Log tag YuR50Dl; R50DL_RESULT_<x> PASS.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50DownloadDeviceTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun log(s: String) = Log.i("YuR50Dl", s)
    private lateinit var server: ServerSocket
    private val served = AtomicLong()
    private val ranges = AtomicInteger()
    private val open = AtomicInteger()
    private val maxOpen = AtomicInteger()
    @Volatile private var throttleBps = 0L
    // Above ForceGrab.SEGMENT_FROM (16 MiB), so the engine splits it with its own settings.
    private val big = ByteArray(20 * 1024 * 1024) { (it % 251).toByte() }
    private val files by lazy {
        mapOf("/old" to ByteArray(300_000) { (it % 97).toByte() }, "/fresh" to ByteArray(300_000) { (it % 97).toByte() },
            "/other" to ByteArray(450_000) { (it % 13).toByte() }, "/big" to big)
    }

    @Before fun start() {
        server = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { serve(s) } }
            }
        }
    }
    @After fun stop() { runCatching { server.close() } }

    private fun serve(sock: java.net.Socket) = sock.use {
        val r = sock.getInputStream().bufferedReader()
        val first = r.readLine() ?: return@use
        var range: String? = null
        while (true) { val l = r.readLine() ?: break; if (l.isEmpty()) break; if (l.startsWith("Range:", true)) range = l.substringAfter(':').trim() }
        val body = files[first.split(' ')[1]] ?: ByteArray(0)
        val from = range?.removePrefix("bytes=")?.substringBefore('-')?.toLongOrNull()
        val to = range?.substringAfter('-')?.toLongOrNull()?.coerceAtMost(body.size - 1L) ?: (body.size - 1L)
        val out = sock.getOutputStream()
        val part = if (from != null) body.copyOfRange(from.toInt(), to.toInt() + 1) else body
        if (from != null) {
            ranges.incrementAndGet()
            out.write("HTTP/1.1 206 Partial Content\r\nContent-Range: bytes $from-$to/${body.size}\r\nContent-Length: ${part.size}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n\r\n".toByteArray())
        } else out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nAccept-Ranges: bytes\r\nConnection: close\r\n\r\n".toByteArray())
        val now = open.incrementAndGet(); maxOpen.accumulateAndGet(now) { a, b -> maxOf(a, b) }
        try {
            val chunk = 16 * 1024
            var i = 0
            val t0 = System.nanoTime()
            while (i < part.size) {
                val n = minOf(chunk, part.size - i)
                out.write(part, i, n); i += n; served.addAndGet(n.toLong())
                val bps = throttleBps
                if (bps > 0) {
                    val due = i * 1_000_000_000L / bps
                    val wait = (due - (System.nanoTime() - t0)) / 1_000_000L
                    if (wait > 0) Thread.sleep(wait)
                }
            }
            out.flush()
        } finally { open.decrementAndGet() }
    }

    private val base get() = "http://127.0.0.1:${server.localPort}"

    private fun partOf(name: String, have: Int): File {
        val f = File(ctx.cacheDir, "r50dl_${System.nanoTime()}.part")
        f.writeBytes(files.getValue(name).copyOf(have))
        File(f.parentFile, f.name + ".size").writeText(files.getValue(name).size.toString())
        return f
    }

    @Test fun a_freshLinkResumesTheSavedPart() = runBlocking {
        throttleBps = 0
        val part = partOf("/old", 120_000)
        served.set(0); ranges.set(0)
        val n = Segmented(OkHttpClient(), 1).download("$base/fresh", emptyMap(), part) { _, _ -> }
        log("resume: total=$n served=${served.get()} ranges=${ranges.get()}")
        assertEquals(300_000L, n)
        assertTrue("a Range request resumed it", ranges.get() >= 1)
        assertTrue("only the missing bytes came again (+ the 1-byte probe): ${served.get()}", served.get() <= 180_000L + 16)
        assertArrayEquals(files.getValue("/fresh"), part.readBytes())
        val other = partOf("/old", 120_000)
        val m = Segmented(OkHttpClient(), 1).download("$base/other", emptyMap(), other) { _, _ -> }
        assertEquals("another file starts over", 450_000L, m)
        assertArrayEquals(files.getValue("/other"), other.readBytes())
        part.delete(); other.delete()
        log("R50DL_RESULT_A PASS")
    }

    @Test fun b_aThrottledHostUsesSeveralConnections() = runBlocking {
        throttleBps = 2_000_000L // 2 MB/s per connection
        val one = File(ctx.cacheDir, "r50dl_one.bin").also { it.delete() }
        maxOpen.set(0)
        var t = System.nanoTime()
        Segmented(OkHttpClient(), 1).download("$base/big", emptyMap(), one) { _, _ -> }
        val single = (System.nanoTime() - t) / 1_000_000L
        val many = File(ctx.cacheDir, "r50dl_many.bin").also { it.delete() }
        maxOpen.set(0)
        t = System.nanoTime()
        Segmented(OkHttpClient(), dev.asfakul.yumeiro.online.download.ForceGrab.connections(false)).download("$base/big", emptyMap(), many) { _, _ -> }
        val parallel = (System.nanoTime() - t) / 1_000_000L
        log("single=${single}ms parallel=${parallel}ms maxOpen=${maxOpen.get()}")
        assertArrayEquals(big, many.readBytes())
        assertTrue("several connections at once: ${maxOpen.get()}", maxOpen.get() >= 2)
        assertTrue("faster than one connection: $parallel ms vs $single ms", parallel < single * 0.75)
        one.delete(); many.delete()
        log("R50DL_RESULT_B PASS")
    }
}
