/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.l10n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-5: Tr and AppLanguage moved to :core-android-l10n, which cannot see :app's restart. MTApplication
 * hands it over ([AppLanguage.restarter]); without it a language change would keep the old text until the next start.
 */
class LanguageRestartWiringTest {
    private fun file(vararg paths: String) = paths.map(::File).first { it.isFile }.readText()
    private val app = file(
        "src/main/java/dev/asfakul/yumeiro/MTApplication.kt",
        "app/src/main/java/dev/asfakul/yumeiro/MTApplication.kt",
    )
    private val module = file(
        "../core-android-l10n/src/main/kotlin/dev/asfakul/yumeiro/l10n/AppLanguage.kt",
        "core-android-l10n/src/main/kotlin/dev/asfakul/yumeiro/l10n/AppLanguage.kt",
    )
    private val wire = "dev.asfakul.yumeiro.l10n.AppLanguage.restarter = dev.asfakul.yumeiro.backup.Restart::now"

    @Test fun theAppSetsItsRestartOnceBeforeTheFirstLanguageUse() {
        assertEquals("one hand-over in MTApplication", 1, app.split(wire).size - 1)
        val at = app.indexOf(wire)
        val firstUse = app.indexOf("dev.asfakul.yumeiro.l10n.Tr.startProcess(")
        assertTrue("Tr.startProcess is in onCreate", firstUse > 0)
        assertTrue("the restart is set before the language is first used", at in 1 until firstUse)
        assertTrue("and after the restart helper process returns", app.indexOf("Restart.isRestartProcess(this)) return") in 1 until at)
    }

    @Test fun theModuleRestartsOnlyThroughTheHook() {
        assertEquals("no direct restart call", -1, module.indexOf("Restart.now("))
        assertEquals(-1, module.indexOf("dev.asfakul.yumeiro.backup"))
        assertTrue(module.contains("val restart = restarter"))
    }
}
