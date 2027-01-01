/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.tracking

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `tracking` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object TrackingPatternHolders : PatternHolders {
    override val owner = "tracking"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.tracking.RefractParse", // r61 Refract poster IMDb ids
        "dev.asfakul.yumeiro.tracking.RefractApi", // r53 item 10 IMDb ids
        "dev.asfakul.yumeiro.tracking.MangaBakaRules", // r75 Q1 id: queries and mangabaka.org links
        "dev.asfakul.yumeiro.tracking.mal.MalTrack", // r39 item 32 MAL id:/link override
        "dev.asfakul.yumeiro.tracking.Trakt",
    )
}
