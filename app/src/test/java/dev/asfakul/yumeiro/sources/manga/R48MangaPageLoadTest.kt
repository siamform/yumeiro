package dev.asfakul.yumeiro.sources.manga

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

/** r48 (#91 manga lag / closing): decodes are limited, pages ahead are listed, a page is downloaded once. */
class R48MangaPageLoadTest {
    @Test fun nextPagesAreReadAhead() {
        assertEquals(listOf(1, 2, 3, 4), MangaPageLoad.ahead(0, 30))
        assertEquals(listOf(28, 29), MangaPageLoad.ahead(27, 30))
        assertEquals(emptyList<Int>(), MangaPageLoad.ahead(29, 30))
        assertEquals(emptyList<Int>(), MangaPageLoad.ahead(0, 0))
    }

    @Test fun atMostTwoDecodesAtOnce() = runBlocking {
        MangaPageLoad.resetPeak()
        (1..12).map { async(Dispatchers.Default) { MangaPageLoad.decode { delay(30); it } } }.awaitAll()
        assertTrue("peak ${MangaPageLoad.peakDecodes}", MangaPageLoad.peakDecodes in 1..MangaPageLoad.DECODES)
    }

    @Test fun aPageAskedTwiceIsDownloadedOnce() = runBlocking {
        val store = MangaPageBytes(Files.createTempDirectory("r48pages").toFile(), 10L * 1024 * 1024)
        val calls = AtomicInteger()
        val fetch: suspend () -> ByteArray = { calls.incrementAndGet(); delay(200); byteArrayOf(1, 2, 3) }
        val all = (1..5).map { async(Dispatchers.Default) { store.get("p1", fetch) } }.awaitAll()
        assertEquals(1, calls.get())
        all.forEach { assertArrayEquals(byteArrayOf(1, 2, 3), it) }
        assertArrayEquals("then from disk", byteArrayOf(1, 2, 3), store.get("p1") { error("no second download") })
    }

    @Test fun aReaderThatStopsWaitingDoesNotCancelTheDownloadForOthers() = runBlocking {
        val store = MangaPageBytes(Files.createTempDirectory("r48pages2").toFile(), 10L * 1024 * 1024)
        val calls = AtomicInteger()
        val fetch: suspend () -> ByteArray = { calls.incrementAndGet(); delay(300); byteArrayOf(9) }
        val ahead = launch(Dispatchers.Default) { store.get("p2", fetch) }
        delay(50)
        val shown = async(Dispatchers.Default) { store.get("p2", fetch) }
        ahead.cancel()
        assertArrayEquals(byteArrayOf(9), shown.await())
        assertEquals(1, calls.get())
    }

    @Test fun aFailedDownloadIsTriedAgain() = runBlocking {
        val store = MangaPageBytes(Files.createTempDirectory("r48pages3").toFile(), 10L * 1024 * 1024)
        val r = runCatching { store.get("p3") { error("offline") } }
        assertTrue(r.isFailure)
        assertArrayEquals(byteArrayOf(4), store.get("p3") { byteArrayOf(4) })
    }
}
