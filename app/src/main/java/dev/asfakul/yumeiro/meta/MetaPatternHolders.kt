/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.meta

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `meta` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object MetaPatternHolders : PatternHolders {
    override val owner = "meta"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.meta.ArtSize", // r42 TMDB art sizes
        "dev.asfakul.yumeiro.meta.MediaDetails", // r41 item 63 synopsis / MangaBaka text clean-up
    )
}
