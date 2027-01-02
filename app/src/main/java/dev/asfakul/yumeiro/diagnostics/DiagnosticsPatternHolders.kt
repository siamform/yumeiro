/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `diagnostics` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object DiagnosticsPatternHolders : PatternHolders {
    override val owner = "diagnostics"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.diagnostics.CrashLog",
        "dev.asfakul.yumeiro.diagnostics.YuError", // item 70: typed errors (auth messages), used by the crash handler
    )
}
