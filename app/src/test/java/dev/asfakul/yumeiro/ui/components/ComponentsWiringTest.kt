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
 * P2-23b-1: BrandMarks, ToolLook and ErrorHelp followed with their drawables and strings; they name the module's own
 * `dev.asfakul.yumeiro.designsystem.R`, never the app's. P2-23b-2: OfflineNotice, YuEditorial and YuLoader too.
 * P2-23c-2: YuSheet (with its SheetHooks), YumeKit and TsukiDialog, with their 7 words. P2-23c-3: YuSearch,
 * SourceSelector and LanguagePicker, with their 13. P2-23d-1: SpaceKit, and MarkProgressSheet with its 6. P2-23d-2:
 * ReaderRotation (the TV edition through ThemeHooks) with its 4, and ScrollMemory (debug builds through MotionHooks).
 * P2-23d-3: StateViews with its 2 words; it logs error messages to `:core-android-diagnostics` (DiagLog).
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
        // P2-23b-1
        "BrandMarks", "ErrorHelp", "ToolLook",
        // P2-23b-2
        "OfflineNotice", "YuEditorial", "YuLoader",
        // P2-23c-2
        "SheetHooks", "TsukiDialog", "YuSheet", "YumeKit",
        // P2-23c-3
        "LanguagePicker", "SourceSelector", "YuSearch",
        // P2-23d-1
        "MarkProgressSheet", "SpaceKit",
        // P2-23d-2
        "ReaderRotation", "ScrollMemory",
        // P2-23d-3
        "StateViews",
    ).map { "$it.kt" }

    @Test fun theModuleHoldsExactlyTheMovedFiles() {
        val files = moved.listFiles { f -> f.name.endsWith(".kt") }!!.map { it.name }.sorted()
        assertEquals(pure.sorted(), files)
        val left = File(app, "dev/asfakul/yumeiro/ui/components")
        for (name in pure) assertFalse("$name is still in :app", File(left, name).exists())
    }

    /** P2-23b-1: the brand marks live only in the module (one resource, one root). */
    @Test fun theBrandMarksMovedWithTheirCode() {
        val appRes = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        val dsRes = File(ds.parentFile, "res")
        val marks = File(moved, "BrandMarks.kt").readText() + File(moved, "ToolLook.kt").readText()
        val names = Regex("""R\.drawable\.([a-z0-9_]+)""").findAll(marks).map { it.groupValues[1] }.toSet()
        assertEquals(17, names.size)
        fun drawables(res: File) = res.listFiles().orEmpty().filter { it.name.startsWith("drawable") }
            .flatMap { it.listFiles().orEmpty().toList() }.map { it.nameWithoutExtension }.toSet()
        val inModule = drawables(dsRes)
        val inApp = drawables(appRes)
        for (n in names) {
            assertTrue("$n is in the module", n in inModule)
            assertFalse("$n is still in :app", n in inApp)
        }
    }

    /**
     * P2-23c-2: the sheet's, the kit's and the dialog's words live only in the module (every language folder).
     * P2-23c-3: the search field's, the source picker's and the language picker's too. P2-23d-1: MarkProgressSheet's. P2-23d-2: ReaderRotation's.
     * P2-23d-3: StateViews'.
     */
    @Test fun theSheetWordsMovedWithTheirCode() {
        val appRes = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        val dsRes = File(ds.parentFile, "res")
        val keys = listOf("close", "see_all", "done", "cant_be_undone", "good_to_know", "heads_up", "important") + listOf(
            "clear_search", "close_search", "filters", "refine", "reset", "search", "selected", "cancel",
            "lp_by_country", "lp_languages", "lp_no_match", "lp_search", "lp_search_country",
        ) + listOf(
            "mark_as_read", "mark_as_unread", "mark_as_watched", "mark_as_unwatched", "mark_read_up_to_here", "mark_watched_up_to_here",
        ) + listOf("rd_rotation", "rd_rot_follow", "rd_rot_portrait", "rd_rot_landscape") +
            listOf("yumeiro_3", "youre_offline_showing_saved_content")
        val base = File(dsRes, "values/strings.xml").readText()
        for (k in keys) assertTrue("$k is in the module", base.contains("<string name=\"$k\">"))
        val appFiles = appRes.listFiles { f -> f.name.startsWith("values") }.orEmpty().map { File(it, "strings.xml") }.filter { it.isFile }
        assertTrue("the app's folders are read", appFiles.size > 20)
        for (f in appFiles) {
            val t = f.readText()
            for (k in keys) assertFalse("$k is still in ${f.parentFile.name}", t.contains("<string name=\"$k\""))
        }
    }

    @Test fun noMovedFileNamesTheAppsCode() {
        val allowed = listOf(
            "dev.asfakul.yumeiro.ui.theme.", "dev.asfakul.yumeiro.ui.motion.", "dev.asfakul.yumeiro.ui.components.",
            "dev.asfakul.yumeiro.performance.", "dev.asfakul.yumeiro.l10n.", "dev.asfakul.yumeiro.designsystem.R",
            // P2-23d-3: StateViews' DiagLog.
            "dev.asfakul.yumeiro.diagnostics.",
        )
        val projectImport = Regex("""^import (dev\.asfakul\.yumeiro\.\S+)""", RegexOption.MULTILINE)
        for (name in pure) {
            val t = File(moved, name).readText()
            assertFalse("$name uses :app's R", t.contains("import dev.asfakul.yumeiro.R\n") || t.contains("dev.asfakul.yumeiro.R."))
            assertFalse("$name uses :app's BuildConfig", t.contains("BuildConfig."))
            assertFalse("$name uses :app's Edition", t.contains("dev.asfakul.yumeiro.Edition"))
            for (m in projectImport.findAll(t)) {
                val what = m.groupValues[1]
                assertTrue("$name imports $what", allowed.any { what.startsWith(it) })
            }
        }
    }
}
