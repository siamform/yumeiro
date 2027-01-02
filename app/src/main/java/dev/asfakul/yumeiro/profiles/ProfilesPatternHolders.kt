/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.profiles

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `profiles` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object ProfilesPatternHolders : PatternHolders {
    override val owner = "profiles"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.profiles.ProfilePrefs", // r62 item 7 extension settings file names
        "dev.asfakul.yumeiro.profiles.Profiles", // F-19 answer normalising
        "dev.asfakul.yumeiro.profiles.ProfileSeed", // BUG-017/022 late-created per-profile file names (ERR-016)
    )
}
