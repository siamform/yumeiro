/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.intel

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `intel` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object IntelPatternHolders : PatternHolders {
    override val owner = "intel"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.intel.Interest", // 22-Dec item 58 topic words
        "dev.asfakul.yumeiro.intel.Tag", // B20 tag names
        "dev.asfakul.yumeiro.intel.MetaCache", // B20 description clean-up
        "dev.asfakul.yumeiro.intel.ai.AiHttp", // B21 AI replies
        "dev.asfakul.yumeiro.intel.ai.AiSettings", // B21 Cloudflare account id
        "dev.asfakul.yumeiro.intel.ai.Assistant", // B21 question parsing
        "dev.asfakul.yumeiro.intel.ai.AiPersonal", // r28 item 31 instructions
        "dev.asfakul.yumeiro.intel.ai.AiKeys", // r28 item 15 key shapes
        "dev.asfakul.yumeiro.intel.ai.AiCatalog", // r28 item 15 model names
        "dev.asfakul.yumeiro.intel.ai.AssistantTalk", // r28 item 32 chat parsing
    )
}
