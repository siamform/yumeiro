/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import org.junit.Assert.assertTrue
import org.junit.Test
import dev.asfakul.yumeiro.testing.SourceTree
import java.io.File

/**
 * Item 70 (spec D): two code rules, checked over the app's own Kotlin sources and, since restructure P2-10d, the
 * core modules' sources too (code moved out of :app in P2-1…P2-10 had left both checks).
 *  1. No empty catch block: a caught error is recorded (DiagLog) or the block says why nothing is needed.
 *  2. runBlocking only where an API forces a blocking call and the thread is known (the list below, with the reason);
 *     anything new goes through [OffMain.block], which names a main-thread wait in DiagLog.
 */
class SourceGuardTest {
    private fun sources() = SourceTree.kotlinFiles()
    private fun rel(f: File) = SourceTree.rel(f)
    private val coreRoots get() = SourceTree.core

    @Test fun theCoreModulesAreChecked() {
        val names = coreRoots.keys
        assertTrue("core modules not found from ${File(".").absolutePath}: $names", names.size >= 14)
        for (m in listOf("core-network", "core-android-network", "core-android-diagnostics", "core-common")) {
            assertTrue("$m is checked", m in names)
        }
        assertTrue(sources().any { rel(it) == "core-android-diagnostics/dev/asfakul/yumeiro/diagnostics/DiagLog.kt" })
        // P2-20: image loading moved out of :app; the guards still read it.
        assertTrue(sources().any { rel(it) == "core-android-image/dev/asfakul/yumeiro/ui/image/ImageHttp.kt" })
        // P2-21b: the theme moved to :core-android-design-system; the guards still read it.
        assertTrue(sources().any { rel(it) == "core-android-design-system/dev/asfakul/yumeiro/ui/theme/Theme.kt" })
    }

    /** P2-9e (BUG-009 lesson): the feature modules are read too, with their module first in the path. */
    @Test fun theFeatureModulesAreChecked() {
        val names = SourceTree.feature.keys
        for (m in listOf("feature-adchain", "feature-cast", "feature-discord", "feature-scrobble", "feature-sports", "feature-stats", "feature-tvsync", "feature-watch-together", "feature-widget", "feature-wireguard")) assertTrue("$m is checked: $names", m in names)
        assertTrue(sources().any { rel(it) == "feature-wireguard/dev/asfakul/yumeiro/network/YuWireGuard.kt" })
        assertTrue(sources().any { rel(it) == "feature-widget/dev/asfakul/yumeiro/widget/ContinueWidget.kt" })
        assertTrue(sources().any { rel(it) == "feature-stats/dev/asfakul/yumeiro/stats/ActivityLog.kt" }) // P2-12
        assertTrue(sources().any { rel(it) == "feature-cast/dev/asfakul/yumeiro/cast/CastSupport.kt" }) // P2-13
        assertTrue(sources().any { rel(it) == "feature-adchain/dev/asfakul/yumeiro/adchain/AdChainHttp.kt" }) // P2-14
        assertTrue(sources().any { rel(it) == "feature-tvsync/dev/asfakul/yumeiro/sync/TvSync.kt" }) // P2-15
        assertTrue(sources().any { rel(it) == "feature-watch-together/dev/asfakul/yumeiro/watch/WatchTogether.kt" }) // P2-16
        assertTrue(sources().any { rel(it) == "feature-sports/dev/asfakul/yumeiro/sports/SportsScores.kt" }) // P2-17
        assertTrue(sources().any { rel(it) == "feature-discord/dev/asfakul/yumeiro/discord/DiscordGateway.kt" }) // P2-18
        assertTrue(sources().any { rel(it) == "feature-scrobble/dev/asfakul/yumeiro/scrobble/Scrobbler.kt" }) // P2-19
    }

    @Test fun noEmptyCatchBlocks() {
        assertTrue("sources not found from ${File(".").absolutePath}", sources().size > 100)
        // Kotlin form only (`catch (e: Type) {}`): JavaScript kept in strings has no type and is not app code.
        val empty = Regex("""catch\s*\(\s*\w+\s*:\s*[\w.]+\s*\)\s*\{\s*\}""")
        val hits = sources().flatMap { f -> empty.findAll(f.readText()).map { "${rel(f)}: ${it.value}" }.toList() }
        assertTrue("empty catch blocks (log it or say why):\n${hits.joinToString("\n")}", hits.isEmpty())
    }

    @Test fun runBlockingOnlyWhereAllowed() {
        val call = Regex("""(?<![\w.])(kotlinx\.coroutines\.)?runBlocking\s*[({]""")
        val counts = sources().filter { !rel(it).endsWith("dev/asfakul/yumeiro/diagnostics/OffMain.kt") }.associate { f ->
            rel(f) to f.readLines().filterNot { l -> l.trimStart().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("import") } }
                .sumOf { l -> call.findAll(l).count() }
        }.filterValues { it > 0 }
        val over = counts.filter { (file, n) -> n > (ALLOWED[file] ?: 0) }
        assertTrue("runBlocking outside the allowed places (use OffMain.block):\n$over", over.isEmpty())
    }

    private companion object {
        /** File → calls, each on a thread that is never main. */
        val ALLOWED = mapOf(
            "eu/kanade/tachiyomi/util/CoroutinesExtensions.kt" to 4, // extension API (blocking parallel maps), extension threads
            "app/cash/quickjs/QuickJs.kt" to 2, // QuickJS API is blocking by contract; script threads
            "com/lagradost/cloudstream3/plugins/PluginManager.kt" to 1, // CloudStream plugin API, extension threads
            "eu/kanade/tachiyomi/torrentutils/TorrentUtils.kt" to 1, // Aniyomi extension API (blocking getTorrentInfo), extension threads
            "com/lagradost/cloudstream3/network/DdosGuardKiller.kt" to 1, // OkHttp interceptor (network thread)
            "dev/asfakul/yumeiro/notify/Inbox.kt" to 1, // test hook
            "dev/asfakul/yumeiro/update/MigrationExportProvider.kt" to 1, // ContentProvider pipe (binder thread)
            "dev/asfakul/yumeiro/online/download/OnlineDownloads.kt" to 1, // inside offMain { }
            "dev/asfakul/yumeiro/online/web/BrowserCheck.kt" to 1, // blocking bridge for extension and script threads
            "dev/asfakul/yumeiro/online/telegram/td/TdFileSource.kt" to 4, // Media3 DataSource (loader thread)
            "dev/asfakul/yumeiro/sources/ecosystem/ScriptHost.kt" to 3, // script engine threads
            "dev/asfakul/yumeiro/sources/js/JsBridge.kt" to 1, // JS engine thread
            "dev/asfakul/yumeiro/subtitles/translate/SubtitleTemp.kt" to 1, // test hook
        )
    }
}
