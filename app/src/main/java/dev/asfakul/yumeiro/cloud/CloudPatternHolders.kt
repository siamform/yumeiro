/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cloud

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `cloud` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object CloudPatternHolders : PatternHolders {
    override val owner = "cloud"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.cloud.CloudNaming", // r53 item 27 YTG Cloud file names
        "dev.asfakul.yumeiro.cloud.CloudSplit", // r53 item 27 TDMP1 caption tags
        "dev.asfakul.yumeiro.cloud.CloudArchive", // r55 item 27 manga / novel archive entry names
        "dev.asfakul.yumeiro.cloud.CloudRestore", // r56 item 27 part names in captions read back
    )
}
