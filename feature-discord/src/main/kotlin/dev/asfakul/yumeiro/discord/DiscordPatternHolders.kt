/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.discord

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `discord` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
// Public since restructure P2-18: RegexWarmup in :app lists it.
object DiscordPatternHolders : PatternHolders {
    override val owner = "discord"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.discord.TokenRules", // r76 Discord sign-in token shape
    )
}
