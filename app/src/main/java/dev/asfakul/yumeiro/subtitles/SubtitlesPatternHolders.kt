/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.subtitles

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `subtitles` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object SubtitlesPatternHolders : PatternHolders {
    override val owner = "subtitles"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.subtitles.auto.AutoCues", // r65 #109-5 cue sentence ends
        "dev.asfakul.yumeiro.subtitles.translate.SubtitleTranslate", // r28 subtitle translation
        "dev.asfakul.yumeiro.subtitles.translate.SubCues", // B20 S6 subtitle parsing
        "dev.asfakul.yumeiro.subtitles.dub.DubPlan", // r54 item 8 spoken subtitle lines
        "dev.asfakul.yumeiro.subtitles.OnlineSubtitlesKt",
        "dev.asfakul.yumeiro.subtitles.SubtitleSitesProviderKt",
    )
}
