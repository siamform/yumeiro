/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.l10n

import java.io.File

/**
 * Restructure P2-11c-1: the resource folders whose strings ship in the app, as tools/l10n/resroots.py lists them: the
 * app's first, then each `feature-*` and `core-android-*` module's `src/main/res` (sorted). The APK merges them, so the
 * localisation checks read them all (the widget's strings move into `:feature-widget` in P2-11c-2).
 */
internal object ResRoots {
    /** The repository root (the folder with settings.gradle.kts; Gradle runs `:app` tests from app/). */
    val repo: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }

    val app: File = File(repo, "app/src/main/res")

    val all: List<File> = listOf(app) + repo.listFiles().orEmpty()
        .filter { it.isDirectory && (it.name.startsWith("feature-") || it.name.startsWith("core-android-")) }
        .sortedBy { it.name }.map { File(it, "src/main/res") }.filter { it.isDirectory }
}
