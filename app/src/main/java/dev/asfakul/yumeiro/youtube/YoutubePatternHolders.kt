/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.youtube

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `youtube` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object YoutubePatternHolders : PatternHolders {
    override val owner = "youtube"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.youtube.YouTubePlaybackKt",
        "dev.asfakul.yumeiro.youtube.YtAccount",
        "dev.asfakul.yumeiro.youtube.YtCookiePaste",
        "dev.asfakul.yumeiro.youtube.YtDiscoveryKt",
        "dev.asfakul.yumeiro.youtube.YtWatchKt",
        "dev.asfakul.yumeiro.youtube.music.YmParser",
        "dev.asfakul.yumeiro.youtube.music.YmParserKt",
        "dev.asfakul.yumeiro.youtube.music.YtMusicApi",
    )
}
