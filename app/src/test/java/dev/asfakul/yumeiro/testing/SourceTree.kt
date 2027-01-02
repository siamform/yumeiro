/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.testing

import java.io.File

/**
 * Restructure P2-10d: the app's main Kotlin sources plus every core module's, for the source-text guards. Code moved out
 * of :app (P2-1…P2-10) must stay under the same rules (SourceGuardTest, RegexGuardTest; BUG-009). Works from app/ (where
 * Gradle runs :app's tests) and from the repository root.
 *
 * P2-9e (BUG-009 lesson, guard review): the feature-* modules too. `:feature-widget` (P2-11c-3) had been outside every
 * source guard; `:feature-wireguard` would have been as well.
 */
object SourceTree {
    /** :app's main sources. */
    val app: File = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    /** The repository root: four levels above app/src/main/java. */
    private val repo: File = app.absoluteFile.parentFile.parentFile.parentFile.parentFile

    /** Module name → main Kotlin sources, for every core-* / core-android-* module, sorted by name. */
    val core: Map<String, File> = repo.listFiles { f -> f.isDirectory && f.name.startsWith("core-") }.orEmpty()
        .sortedBy { it.name }.associate { it.name to File(it, "src/main/kotlin") }.filterValues { it.isDirectory }

    /** Module name → main Kotlin sources, for every feature-* module, sorted by name. */
    val feature: Map<String, File> = repo.listFiles { f -> f.isDirectory && f.name.startsWith("feature-") }.orEmpty()
        .sortedBy { it.name }.associate { it.name to File(it, "src/main/kotlin") }.filterValues { it.isDirectory }

    /** Every module the guards read besides :app: the core modules, then the feature modules. */
    val modules: Map<String, File> = core + feature

    /** Every main .kt file: :app's first, then each core module's, then each feature module's. */
    fun kotlinFiles(): List<File> = (listOf(app) + modules.values).flatMap { r -> r.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }

    /** `dev/…` for :app (as the guards always said); `<module>/dev/…` for a core or feature module, so keys never clash. */
    fun rel(f: File): String {
        val c = modules.entries.firstOrNull { f.startsWith(it.value) }
        return if (c != null) c.key + "/" + f.relativeTo(c.value).invariantSeparatorsPath else f.relativeTo(app).invariantSeparatorsPath
    }
}
