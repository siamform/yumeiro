/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-21a / P2-21b: the theme reaches the app only through [ThemeHooks]. This checks the app sets all three,
 * first in `MTApplication.onCreate` (before the restore and any activity), that no theme file in
 * `:core-android-design-system` names `:app` code, and that only `LaunchLook` (app-root window code) stays in `:app`.
 */
class ThemeWiringTest {
    private val app = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    // Restructure P2-21b: the theme is in :core-android-design-system (same packages); only LaunchLook stays here.
    private val ds = listOf(File("../core-android-design-system/src/main/kotlin"), File("core-android-design-system/src/main/kotlin")).first { it.isDirectory }
    private val theme = File(ds, "dev/asfakul/yumeiro/ui/theme")

    @Test fun theAppSetsEveryHookFirst() {
        val src = File(app, "dev/asfakul/yumeiro/MTApplication.kt").readText()
        val restore = src.indexOf("dev.asfakul.yumeiro.startup.AppStartup.restore(this)")
        assertTrue("the restore is there", restore > 0)
        val hooks = listOf(
            "ThemeHooks.isTvEdition = { dev.asfakul.yumeiro.Edition.isTv }",
            "ThemeHooks.onPaletteInit = { c -> dev.asfakul.yumeiro.ui.components.ProviderLogoSettings.load(c) }",
            "ThemeHooks.nonFatal = { where, error -> dev.asfakul.yumeiro.diagnostics.CrashLog.nonFatal(where, error) }",
        )
        for (h in hooks) {
            val at = src.indexOf(h)
            assertTrue("set: $h", at >= 0)
            assertTrue("before the restore: $h", at < restore)
        }
    }

    @Test fun noThemeFileNamesTheAppsCode() {
        val gone = listOf(
            "ui.components.ProviderLogoSettings", "ui.components.YuSheet", "dev.asfakul.yumeiro.Edition",
            "diagnostics.CrashLog", "import dev.asfakul.yumeiro.R\n", "ui.screens.", "ui.tv.TvMode",
        )
        val files = theme.listFiles { f -> f.name.endsWith(".kt") }!!.filter { it.name != "ThemeHooks.kt" }
        assertTrue("the theme moved", files.size >= 16)
        files.forEach { f ->
            val t = f.readText()
            for (g in gone) assertFalse("${f.name} names $g", t.contains(g))
        }
        assertTrue(File(ds, "dev/asfakul/yumeiro/ui/tv/LocalTvMode.kt").readText().contains("val LocalTvMode = staticCompositionLocalOf { false }"))
        assertFalse(File(app, "dev/asfakul/yumeiro/ui/tv/TvMode.kt").readText().contains("val LocalTvMode"))
    }

    @Test fun onlyTheLaunchLookStaysInTheApp() {
        val left = File(app, "dev/asfakul/yumeiro/ui/theme").list()!!.sorted()
        assertEquals(listOf("LaunchLook.kt"), left)
        assertFalse(File(app, "dev/asfakul/yumeiro/ui/tv/LocalTvMode.kt").exists())
    }
}
