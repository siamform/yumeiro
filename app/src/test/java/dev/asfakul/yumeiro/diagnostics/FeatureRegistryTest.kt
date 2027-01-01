/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import dev.asfakul.yumeiro.testing.SourceTree
import dev.asfakul.yumeiro.diagnostics.FeatureContainment.Feature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Restructure P2-10f (rebuild diagnostics contract): every package string a feature registers for error classification
 * names real code. They are plain strings (a hidden edge), so a package rename or a move would silently stop counting
 * that feature's errors. Reads `:app` and every core module (the stack names the class, wherever it lives).
 */
class FeatureRegistryTest {
    private val declared = Regex("""^\s*(?:(?:public|internal|private|data|sealed|abstract|open|enum|inner|value|fun)\s+)*(?:class|object|interface)\s+(\w+)""", RegexOption.MULTILINE)
    private val pkgLine = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE)

    /** `package.File`, `package.Type` for each declared type, and `package.` for every main source file. */
    private val names: Set<String> by lazy {
        SourceTree.kotlinFiles().flatMap { f ->
            val text = f.readText()
            val pkg = pkgLine.find(text)?.groupValues?.get(1) ?: return@flatMap emptyList()
            listOf("$pkg.", "$pkg.${f.nameWithoutExtension}") + declared.findAll(text).map { "$pkg.${it.groupValues[1]}" }
        }.toSet()
    }

    @Test fun everyRegisteredPackageNamesRealCode() {
        assertTrue("too few sources read: ${names.size}", names.size > 1_000)
        val dead = FeatureContainment.owners.registered.flatMap { (f, packages) ->
            packages.filter { p -> names.none { it.contains(p) } }.map { dead -> "${f.name}: \"$dead\"" }
        }
        assertTrue("registered package strings that name no code (renamed or moved?):\n" + dead.joinToString("\n"), dead.isEmpty())
    }

    private fun err(cls: String) = RuntimeException("x").apply { stackTrace = arrayOf(StackTraceElement(cls, "run", "F.kt", 1)) }

    /** BUG-010: Live TV and the script ecosystems had strings that named no code, so their errors counted elsewhere. */
    @Test fun liveTvAndScriptEcosystemErrorsCountForTheirOwnFeature() {
        val f = FeatureContainment
        assertEquals(Feature.LIVE_TV, f.classify("init", err("dev.asfakul.yumeiro.stream.LiveFind")))
        assertEquals(Feature.LIVE_TV, f.classify("init", err("dev.asfakul.yumeiro.ui.screens.stream.LiveTvHubKt")))
        assertEquals(Feature.LIVE_TV, f.classify("init", err("dev.asfakul.yumeiro.online.LiveGuide")))
        assertEquals(Feature.SCRIPT_ECOSYSTEMS, f.classify("init", err("dev.asfakul.yumeiro.sources.ecosystem.SkyStreamAdapter")))
        assertEquals(Feature.SCRIPT_ECOSYSTEMS, f.classify("init", err("dev.asfakul.yumeiro.sources.js.JsEngine")))
        // Unchanged neighbours: the rest of the stream and player code is Player; cloudstream and extension code is Extensions.
        assertEquals(Feature.PLAYER, f.classify("init", err("dev.asfakul.yumeiro.stream.StreamResolver")))
        assertEquals(Feature.PLAYER, f.classify("init", err("dev.asfakul.yumeiro.player.LivePlayer")))
        assertEquals(Feature.PLAYER, f.classify("init", err("dev.asfakul.yumeiro.ui.screens.stream.StreamScreenKt")))
        assertEquals(Feature.EXTENSIONS, f.classify("init", err("dev.asfakul.yumeiro.online.ExtensionManager")))
        assertEquals(Feature.EXTENSIONS, f.classify("init", err("com.lagradost.cloudstream3.MainAPI")))
        assertEquals(Feature.UPCOMING, f.classify("init", err("dev.asfakul.yumeiro.online.upcoming.TvmazeSchedule")))
    }

    @Test fun everyFeatureIsRegisteredOnce() {
        val keys = FeatureContainment.owners.registered.map { it.first }
        assertEquals(Feature.entries.toSet(), keys.toSet())
        assertEquals(keys.size, keys.toSet().size)
        assertEquals("Extensions is tried last", Feature.EXTENSIONS, keys.last())
    }
}
