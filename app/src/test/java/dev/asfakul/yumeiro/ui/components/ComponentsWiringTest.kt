/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-23a: the 28 pure ui/components files live in `:core-android-design-system` (same package). This checks
 * that exactly they are there, that none is left in `:app`, and that none names `:app` code: the only project code they
 * import is the theme, the motion package, the components themselves and the two core modules the design system uses.
 */
class ComponentsWiringTest {
    private val app = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private val ds = listOf(File("../core-android-design-system/src/main/kotlin"), File("core-android-design-system/src/main/kotlin")).first { it.isDirectory }
    private val moved = File(ds, "dev/asfakul/yumeiro/ui/components")
    private val pure = listOf(
        "A11yLabel", "AdaptiveLogo", "AfterFirstFrame", "Artwork", "AtLeastColumns", "ChapterSwipe", "Entrance",
        "FloatingPlayerArea", "GlassButtons", "HideOnScroll", "Kana", "LifecycleState", "LogoUrls", "ModeSwitcher", "Motion",
        "PageChrome", "PageSwap", "Pills", "ShaderPrewarm", "SpaceSeal", "StagedList", "TabItems", "TabSearch", "TabSwipe",
        "YuIcon", "YuMark", "YuTabs", "YumixLogo",
    ).map { "$it.kt" }

    @Test fun theModuleHoldsExactlyThePureFiles() {
        val files = moved.listFiles { f -> f.name.endsWith(".kt") }!!.map { it.name }.sorted()
        assertEquals(pure.sorted(), files)
        val left = File(app, "dev/asfakul/yumeiro/ui/components")
        for (name in pure) assertFalse("$name is still in :app", File(left, name).exists())
    }

    @Test fun noMovedFileNamesTheAppsCode() {
        val allowed = listOf(
            "dev.asfakul.yumeiro.ui.theme.", "dev.asfakul.yumeiro.ui.motion.", "dev.asfakul.yumeiro.ui.components.",
            "dev.asfakul.yumeiro.performance.", "dev.asfakul.yumeiro.l10n.",
        )
        val projectImport = Regex("""^import (dev\.asfakul\.yumeiro\.\S+)""", RegexOption.MULTILINE)
        for (name in pure) {
            val t = File(moved, name).readText()
            assertFalse("$name uses :app's R", t.contains("import dev.asfakul.yumeiro.R\n") || t.contains("dev.asfakul.yumeiro.R."))
            assertFalse("$name uses :app's BuildConfig", t.contains("BuildConfig."))
            for (m in projectImport.findAll(t)) {
                val what = m.groupValues[1]
                assertTrue("$name imports $what", allowed.any { what.startsWith(it) })
            }
        }
    }
}
