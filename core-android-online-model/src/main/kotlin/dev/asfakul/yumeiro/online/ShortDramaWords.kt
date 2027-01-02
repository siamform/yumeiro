/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

/**
 * Restructure P2-24d: the short-drama words, moved unchanged from sources.drama.YumeiroDrama (SHORT_DRAMA, isShortDrama)
 * so ExtensionFormats.withShortDrama no longer reaches into the sources feature. YumeiroDrama keeps both names as
 * delegates.
 */
object ShortDramaWords {
    /** Words that mark a short-drama source or title (market shelf and category). */
    val SHORT_DRAMA = Regex(
        "(?i)\\b(dramabox|drama ?box|reelshort|reel ?short|shortmax|short ?max|netshort|goodshort|flextv|flex ?tv|dramawave|drama ?wave|" +
            "freereels|free ?reels|flickreels|moboreels|topshort|stardust ?tv|shorttv|short ?tv|minidrama|mini ?drama|short ?drama[s]?|micro ?drama|vertical ?drama|dracin|onshort|melolo|dramabite|kalostv|sereal\\+?)\\b",
    )

    fun isShortDrama(vararg text: String?): Boolean = text.any { !it.isNullOrBlank() && SHORT_DRAMA.containsMatchIn(it) }
}
