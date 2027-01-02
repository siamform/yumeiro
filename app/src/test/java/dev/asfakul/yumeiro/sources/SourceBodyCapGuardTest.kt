/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SO-15 / SO-21 / SO-38: every answer a source reads goes through a size cap (`stringAtMost`, `bytesAtMost`,
 * `copyAtMost` in `:core-network`, or the script runtimes' own caps), so one wrong or hostile host cannot use up the
 * phone's memory or disk. Guard: no uncapped `body.string()`, `body.bytes()` or `byteStream().copyTo(` comes back.
 * ON-12: the same for the online readers of fixed public APIs, and no uncapped `readBytes()` there.
 */
class SourceBodyCapGuardTest {
    private val network = """\bbody\??\.(string|bytes)\(\)|byteStream\(\)\.copyTo\("""
    /** Sources also read their own files with `readBytes()`; the online readers listed below read only answers. */
    private val sourceReads = Regex(network)
    private val onlineReads = Regex("""$network|\.readBytes\(\)""")
    private val main = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    private fun hits(dir: File, uncapped: Regex = onlineReads): List<String> = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { f ->
        f.readLines().mapIndexedNotNull { i, line -> if (uncapped.containsMatchIn(line)) "${f.relativeTo(main)}:${i + 1}" else null }
    }.toList()

    @Test fun noSourceReadsAnAnswerWithoutACap() {
        val dir = File(main, "dev/asfakul/yumeiro/sources")
        assertTrue(dir.isDirectory)
        assertEquals("uncapped reads", emptyList<String>(), hits(dir, sourceReads))
        val index = File(dir, "tachiyomi/TachiyomiIndex.kt").readText()
        assertTrue("a gzip index is unpacked with a cap", "use { it.bytesAtMost(MAX_UNZIPPED) }" in index && "it.readBytes()" !in index)
    }

    @Test fun onlinePublicApiReadersHaveACap() {
        val online = File(main, "dev/asfakul/yumeiro/online")
        val files = listOf("EpisodeStills.kt", "meta", "upcoming/TvmazeSchedule.kt", "upcoming/MovieReleases.kt", "subtitles",
            "anime", "telegram/TelegramPublic.kt", "download/DownloadSize.kt", "download/SubtitleSaver.kt", "blacksource", "vault")
        val found = files.flatMap { f -> File(online, f).also { assertTrue(f, it.exists()) }.let(::hits) }
        assertEquals("uncapped reads", emptyList<String>(), found)
    }
}
