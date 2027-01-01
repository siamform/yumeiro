/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.sources.js.JsEngine
import dev.asfakul.yumeiro.sources.novel.NovelEngine
import dev.asfakul.yumeiro.sources.novel.NovelPlugin
import dev.asfakul.yumeiro.sources.novel.NovelSources
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * BUG-021: a novel / JS source's QuickJS runtime was closed while a call ran in it ("All sources" with five or more
 * LNReader plugins let the least recently used engine go at once; install / rollback / clear data / uninstall did the
 * same), and a call on a closed engine made a new runtime that no map held (never closed). Now a close waits for the
 * running call, a closed engine never makes a runtime again and hands the call to the source's engine now, and the
 * novel cache only lets idle engines go. The QuickJS runtime itself is native, so these tests stay before it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScriptEngineCloseTest {
    private val context get() = ApplicationProvider.getApplicationContext<Application>()
    private val plugin = NovelPlugin("close-test", "Close test", "https://example.com", "en", "1", "", "")

    private fun novel(reopen: (() -> NovelEngine?)? = null) = NovelEngine(context, plugin, "", OkHttpClient(), reopen)

    private fun stoppedMessage(block: suspend () -> Unit): String {
        val error = runBlocking { runCatching { block() }.exceptionOrNull() }
        // JUnit's fail() returns Unit, so a throw keeps the smart cast.
        if (error !is IllegalStateException) throw AssertionError("the call on a closed engine did not stop: $error")
        return error.message.orEmpty()
    }

    @Test fun closedNovelEngineAsksForTheSourcesEngineAndNeverStartsItsOwn() {
        var asked = 0
        val e = novel { asked++; null }
        assertFalse(e.isClosed)
        e.close()
        assertTrue(e.isClosed)
        assertFalse("close on an idle engine holds no lock", e.busy)
        assertEquals(NovelEngine.STOPPED, stoppedMessage { e.call("popularNovels", emptyList()) })
        assertEquals(1, asked)
    }

    @Test fun novelCallIsHandedOnAtMostTwice() {
        var made = 0
        lateinit var next: () -> NovelEngine?
        next = { made++; novel(next).also { it.close() } }
        val first = novel(next).also { it.close() }
        assertEquals(NovelEngine.STOPPED, stoppedMessage { first.call("searchNovels", emptyList()) })
        assertEquals("one call passed through more closed engines than allowed", 2, made)
    }

    @Test fun novelEngineThatGetsItselfBackStops() {
        lateinit var self: NovelEngine
        self = novel { self }
        self.close()
        assertEquals(NovelEngine.STOPPED, stoppedMessage { self.call("parseNovel", emptyList()) })
    }

    @Test fun closedJsEngineAsksForTheSourcesEngineAndNeverStartsItsOwn() {
        var asked = 0
        val e = JsEngine(context, "bug021", "{}", "", reopen = { asked++; null })
        assertFalse(e.isClosed)
        e.close()
        assertTrue(e.isClosed)
        assertEquals(JsEngine.STOPPED, stoppedMessage { e.call("getPopular(1)") })
        assertEquals(1, asked)
    }

    @Test fun jsCallIsHandedOnAtMostTwice() {
        var made = 0
        lateinit var next: () -> JsEngine?
        next = { made++; JsEngine(context, "bug021b", "{}", "", next).also { it.close() } }
        val first = JsEngine(context, "bug021b", "{}", "", next).also { it.close() }
        assertEquals(JsEngine.STOPPED, stoppedMessage { first.call("getLatestUpdates(1)") })
        assertEquals(2, made)
    }

    @Test fun novelCacheLetsOnlyAnIdleEngineGo() {
        val lru = listOf("a" to true, "b" to false, "c" to false, "d" to false)
        assertEquals("b", NovelSources.idleToClose(lru, keep = "d"))
        assertEquals("the newest engine is never the one let go", "c", NovelSources.idleToClose(listOf("a" to true, "c" to false, "new" to false), keep = "new"))
        assertNull("every engine busy: none is closed", NovelSources.idleToClose(listOf("a" to true, "b" to true, "new" to false), keep = "new"))
        assertNull(NovelSources.idleToClose(emptyList(), keep = "x"))
    }

    /** Guard: no path closes a runtime without the engine lock again. */
    @Test fun nothingClosesARuntimeOutsideTheLock() {
        val src = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        fun read(p: String) = File(src, "dev/asfakul/yumeiro/sources/$p").readText()
        val novelSources = read("novel/NovelSources.kt")
        assertFalse("the cache closes the least recently used engine even while a call runs in it", novelSources.contains("engines.entries.first().let"))
        assertTrue(novelSources.contains("trimEngines(keep = p.id)"))
        for (f in listOf("novel/NovelEngine.kt", "js/JsEngine.kt")) {
            val t = read(f)
            assertTrue("$f: close must wait for the engine lock", t.contains("CLOSER.launch { mutex.withLock { closeRuntime() } }"))
            assertTrue("$f: a closed engine must not start a runtime", t.contains("if (closed) null else callLocked("))
            assertEquals("$f: QuickJsGuard.close only in closeRuntime and the failed-start path", 2, Regex("""QuickJsGuard(::|\.)close""").findAll(t).count())
        }
    }
}
