/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r33

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** r33 item 36: no Japanese + English paired labels (書庫 · Library); decorative stamps behind icons stay. */
class GroupR33LabelsTest {
    private val cjk = Regex("[\\u3040-\\u30ff\\u4e00-\\u9fff]")
    private val paired = Regex("[\\u3040-\\u30ff\\u4e00-\\u9fff]+\\s*[·—]\\s*[A-Za-z]|[A-Za-z]\\s*[·—]\\s*[\\u3040-\\u30ff\\u4e00-\\u9fff]+")

    @Test fun kanaOverlinesAreOffForGood() {
        // Restructure P2-21b: ThemeSettings.kt moved to :core-android-design-system (same package).
        val s = File(listOf(File("../core-android-design-system/src/main/kotlin"), File("core-android-design-system/src/main/kotlin")).first { it.isDirectory }, "dev/asfakul/yumeiro/ui/theme/ThemeSettings.kt").readText()
        assertTrue(s.contains("private val _kana = MutableStateFlow(false)"))
        assertFalse("no saved switch brings them back", s.contains("p.getBoolean(KEY_KANA"))
        val ex = File("src/main/java/dev/asfakul/yumeiro/ui/screens/settings/SettingsExtras.kt").readText()
        assertFalse("the Japanese accents switch is gone", ex.contains("toggle_kana"))
    }

    @Test fun englishStringsHaveNoPairedJapanese() {
        // Restructure P2-21b: the theme's words moved to :core-android-design-system's values; both are read.
        val ds = listOf(File("../core-android-design-system/src/main/res/values/strings.xml"), File("core-android-design-system/src/main/res/values/strings.xml")).first { it.isFile }
        val bad = Regex("<string name=\"([^\"]+)\">([^<]*)</string>").findAll(File("src/main/res/values/strings.xml").readText() + ds.readText())
            .filter { paired.containsMatchIn(it.groupValues[2]) }.map { it.groupValues[1] }.toList()
        assertTrue("paired labels left: $bad", bad.isEmpty())
    }

    @Test fun codeShowsNoPairedLiteral() {
        // Restructure P2-21b: the theme (its labels) is in :core-android-design-system now; both are read.
        val ds = listOf(File("../core-android-design-system/src/main/kotlin"), File("core-android-design-system/src/main/kotlin")).first { it.isDirectory }
        val bad = (File("src/main/java").walkTopDown() + ds.walkTopDown()).filter { it.isFile && it.extension == "kt" }.flatMap { f ->
            f.readLines().withIndex().filter { (_, l) ->
                val t = l.trim()
                !t.startsWith("//") && !t.startsWith("*") && !t.startsWith("/*") && Regex("\"[^\"]*\"").findAll(l.substringBefore("//")).any { paired.containsMatchIn(it.value) }
            }.map { "${f.name}:${it.index + 1}" }
        }.toList()
        assertTrue("paired literals left: $bad", bad.isEmpty())
    }

    @Test fun ungatedKanjiLabelsAreGone() {
        val home = File("src/main/java/dev/asfakul/yumeiro/ui/screens/home/HomeScreen.kt").readText()
        assertFalse("Spaces group label shows no kanji", home.contains("Text(kanji, color = p.accent"))
        assertFalse("mood card shows no kanji", home.contains("Text(mood.kanji"))
        // Restructure P2-23b-1: ToolLook.kt moved to :core-android-design-system (same package).
        val tools = File(listOf(File("../core-android-design-system/src/main/kotlin"), File("core-android-design-system/src/main/kotlin")).first { it.isDirectory }, "dev/asfakul/yumeiro/ui/components/ToolLook.kt")
        assertTrue(cjk.containsMatchIn(tools.readText()))
    }
}
