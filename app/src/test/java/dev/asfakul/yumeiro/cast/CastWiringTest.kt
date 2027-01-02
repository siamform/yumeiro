/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-13: CastSupport is in `:feature-cast` (its own rules: CastHooksTest and the moved tests there). This
 * keeps the app's side: the subtitle decoder hook is the one the code called before the move, the Cast framework still
 * finds the options provider (declared once, in the module's manifest) and R8 still keeps it.
 */
class CastWiringTest {
    private val app = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private val repo = app.absoluteFile.parentFile.parentFile.parentFile.parentFile
    private val provider = "dev.asfakul.yumeiro.cast.CastOptionsProvider"

    @Test fun theAppSetsTheDecoderHook() {
        val src = File(app, "dev/asfakul/yumeiro/MTApplication.kt").readText()
        assertTrue(src.contains("dev.asfakul.yumeiro.cast.CastSupport.decodeText = { bytes -> dev.asfakul.yumeiro.online.subtitles.SubtitleArchive.decode(bytes) }"))
    }

    @Test fun theOptionsProviderIsDeclaredOnceAndKept() {
        val module = File(repo, "feature-cast/src/main/AndroidManifest.xml").readText()
        val shell = File(repo, "app/src/main/AndroidManifest.xml").readText()
        val meta = "com.google.android.gms.cast.framework.OPTIONS_PROVIDER_CLASS_NAME"
        assertTrue("the module declares the provider", module.contains(meta) && module.contains("android:value=\"$provider\""))
        assertEquals("declared once (not in the app's manifest too)", 0, Regex(Regex.escape(meta)).findAll(shell).count())
        assertTrue("R8 keeps its constructor", File(repo, "app/proguard-rules.pro").readText().contains("-keep class $provider { <init>(); }"))
    }
}
