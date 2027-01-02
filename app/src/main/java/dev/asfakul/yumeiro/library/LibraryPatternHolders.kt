/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.library

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `library` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object LibraryPatternHolders : PatternHolders {
    override val owner = "library"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.library.LocalLibrary", // r48 #91 episode numbers from file names
        "dev.asfakul.yumeiro.library.LocalLibrary\$NaturalOrder",
        "dev.asfakul.yumeiro.library.LocalDetails", // r48 #91 AniList episode names, plain text
    )
}
