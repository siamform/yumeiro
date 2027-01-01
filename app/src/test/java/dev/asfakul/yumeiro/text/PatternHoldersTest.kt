/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Restructure P2-3 and BUG-008: each package owns its pattern holder list, and a minified build keeps every listed name
 * (RegexWarmup finds them with Class.forName). RegexGuardTest checks that the lists are complete; this checks who owns
 * each name and that the R8 rules match the lists exactly. Runs with the module (app/) as the working directory.
 */
class PatternHoldersTest {
    private val root = "dev.asfakul.yumeiro"
    private val extensionApi = "extension-api"

    @Test
    fun eachListLivesInItsOwnersPackageAndNamesOnlyItsClasses() {
        val wrong = RegexWarmup.HOLDERS.flatMap { h ->
            val pkg = h::class.java.name.substringBeforeLast('.')
            if (h.owner == extensionApi) {
                val home = if (pkg == "$root.text") emptyList() else listOf("${h::class.java.name} should be in $root.text")
                home + h.classNames.filter { it.startsWith("$root.") }.map { "$it is app code, not extension API (${h.owner})" }
            } else {
                val home = if (pkg == "$root.${h.owner}") emptyList() else listOf("${h::class.java.name} should be in $root.${h.owner}")
                home + h.classNames.filterNot { it.startsWith("$root.${h.owner}.") }.map { "$it is not in the ${h.owner} package" }
            }
        }
        assertTrue("Pattern holder lists out of place:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun ownersAndNamesAreListedOnce() {
        val owners = RegexWarmup.HOLDERS.map { it.owner }
        assertEquals("owners listed twice", owners.distinct(), owners)
        val all = RegexWarmup.HOLDERS.flatMap { it.classNames }
        val twice = all.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertTrue("names listed twice: $twice", twice.isEmpty())
        assertEquals(all, RegexWarmup.CLASSES)
    }

    @Test
    fun theUiListIsWarmedFirst() {
        assertEquals("ui", RegexWarmup.HOLDERS.first().owner)
    }

    @Test
    fun theR8RulesKeepExactlyTheListedNames() {
        val prefix = "-keepnames class "
        val lines = File("proguard-pattern-holders.pro").readLines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
        val odd = lines.filterNot { it.startsWith(prefix) && ' ' !in it.removePrefix(prefix) }
        assertTrue("proguard-pattern-holders.pro lines that are not a plain -keepnames rule: $odd", odd.isEmpty())
        val kept = lines.map { it.removePrefix(prefix) }
        val listed = RegexWarmup.CLASSES.toSet()
        val add = listed - kept.toSet()
        val remove = kept.toSet() - listed
        assertTrue(
            "Fix app/proguard-pattern-holders.pro.\nAdd:\n" + add.sorted().joinToString("\n") { "$prefix$it" } +
                "\nRemove:\n" + remove.sorted().joinToString("\n") { "$prefix$it" },
            add.isEmpty() && remove.isEmpty(),
        )
        assertEquals("rules listed twice", kept.distinct().size, kept.size)
    }

    @Test
    fun everyMinifiedBuildUsesTheRules() {
        val gradle = File("build.gradle.kts").readText()
        val release = Regex("""release \{[^}]*?proguardFiles\(([^)]*\))[^)]*\)""").find(gradle)
        assertTrue("the release build type sets no proguardFiles", release != null)
        assertTrue("release proguardFiles must include proguard-pattern-holders.pro", "\"proguard-pattern-holders.pro\"" in release!!.value)
        // The preview build type copies release, rules included.
        assertTrue("preview must start from release", "initWith(getByName(\"release\"))" in gradle)
        assertEquals("proguardFiles is set once (a second set could drop the rules)", 1, Regex("""\bproguardFiles\(""").findAll(gradle).count())
    }
}
