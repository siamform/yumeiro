/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.audiostory

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `audiostory` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object AudiostoryPatternHolders : PatternHolders {
    override val owner = "audiostory"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.audiostory.AudiobookBanglaParse", // 22-Dec item 19 story cards
        "dev.asfakul.yumeiro.audiostory.FeedParse", // 22-Dec item 19 feeds
        "dev.asfakul.yumeiro.audiostory.Html", // 22-Dec item 19 text clean-up
        "dev.asfakul.yumeiro.audiostory.AudioStoryRepository", // 22-Dec item 19 search
        "dev.asfakul.yumeiro.audiostory.AudioStoryCatalog", // 22-Dec item 19 adult filter
    )
}
