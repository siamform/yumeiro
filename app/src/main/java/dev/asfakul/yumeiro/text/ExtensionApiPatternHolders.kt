/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.text

/**
 * Restructure P2-3: the classes of the CloudStream and Aniyomi extension API code under `com.lagradost` and `eu.kanade` (no feature map yet) whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object ExtensionApiPatternHolders : PatternHolders {
    override val owner = "extension-api"

    override val classNames = listOf(
        "com.lagradost.cloudstream3.ui.home.HomeViewModelKt",
        "com.lagradost.cloudstream3.extractors.VidSrcExtractorKt",
        "com.lagradost.cloudstream3.network.DdosGuardKillerKt",
        "com.lagradost.cloudstream3.plugins.PluginManager",
        "com.lagradost.cloudstream3.plugins.RepositoryManagerKt",
        "eu.kanade.tachiyomi.animesource.model.Video",
    )
}
