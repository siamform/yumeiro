/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * BUG-009: the classes of the `security` packages whose static initialiser compiles patterns, warmed off the main thread
 * by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the set complete (the core modules too, P2-10d), and
 * each name needs a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object SecurityPatternHolders : PatternHolders {
    override val owner = "security"

    override val classNames = listOf(
        // P1-7 moved the crash-report scrub patterns here from diagnostics.CrashLog; DiagLog scrubs every line with it.
        "dev.asfakul.yumeiro.security.core.Redaction",
    )
}
