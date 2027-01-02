/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ST-05 / ST-08 (prompt 031): the per-stream maps drop the least recently used entry, never the one just
 * registered, and the player's stream map no longer grows for the life of the process.
 */
class StreamMapsBoundTest {
    private val pass = Interceptor { it.proceed(it.request()) }

    @After fun tearDown() { StreamInterceptors.clear() }

    @Test fun theNewestInterceptorStreamIsKept() {
        StreamInterceptors.clear()
        val urls = (0..StreamInterceptors.MAX + 10).map { "https://cdn.example/st05-$it.m3u8" }
        urls.forEach { StreamInterceptors.register(it, listOf(pass)) }
        assertTrue("the stream just registered keeps its interceptors", StreamInterceptors.has(urls.last()))
        assertEquals(StreamInterceptors.MAX, urls.count { StreamInterceptors.has(it) })
        assertFalse("the oldest goes first", StreamInterceptors.has(urls.first()))
    }

    @Test fun aStreamInUseIsNotDropped() {
        StreamInterceptors.clear()
        val playing = "https://cdn.example/st05-playing.m3u8"
        StreamInterceptors.register(playing, listOf(pass))
        val base = OkHttpClient()
        repeat(StreamInterceptors.MAX * 2) {
            StreamInterceptors.register("https://cdn.example/st05-other-$it.m3u8", listOf(pass))
            // The player asks for its stream's client (StreamMediaFactory, StreamResolver); that lookup is the use
            // that keeps it fresh. has() is a plain check and does not count as use.
            assertTrue(StreamInterceptors.clientFor(playing, base) !== base)
        }
        assertTrue(StreamInterceptors.has(playing))
    }

    @Test fun theStreamMapIsBoundedAndKeepsThePlayingStream() {
        val playing = "https://cdn.example/st08-playing-${System.nanoTime()}.m3u8"
        StreamRepository.register(StreamRequest(url = playing, title = "Playing"))
        val others = (0 until StreamRepository.MAX_ACTIVE * 2).map { "https://cdn.example/st08-$it-${System.nanoTime()}.m3u8" }
        others.forEach {
            StreamRepository.register(StreamRequest(url = it))
            assertNotNull("the player reads its stream all the time", StreamRepository.requestFor(playing))
        }
        assertNull("old streams leave the map", StreamRepository.requestFor(others.first()))
        assertNotNull(StreamRepository.requestFor(others.last()))
    }
}
