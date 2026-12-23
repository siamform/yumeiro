/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import dev.asfakul.yumeiro.R

/**
 * 22-Dec item 14: the integrations' real marks (Simple Icons, CC0) instead of letter boxes. A service without a
 * published mark keeps its letters.
 */
object BrandMarks {
    fun of(key: String): Int? = when (key.lowercase()) {
        "anilist" -> R.drawable.ic_brand_anilist
        "mal", "myanimelist" -> R.drawable.ic_brand_myanimelist
        "kitsu" -> R.drawable.ic_brand_kitsu
        "trakt" -> R.drawable.ic_brand_trakt
        "simkl" -> R.drawable.ic_brand_simkl
        "lastfm", "last.fm" -> R.drawable.ic_brand_lastfm
        "tmdb" -> R.drawable.ic_brand_tmdb
        "telegram" -> R.drawable.ic_brand_telegram
        "youtube" -> R.drawable.ic_brand_youtube
        "reddit" -> R.drawable.ic_brand_reddit
        "github" -> R.drawable.ic_brand_github
        "discord" -> R.drawable.ic_brand_discord
        else -> null
    }

    /**
     * Owner 2026-12-23 (logos come from Google): services without a vector mark show their own full-colour logo, the
     * site icon Google's favicon service serves for the official site (subdl.com, getrefract.app). Drawn untinted.
     */
    fun logo(key: String): Int? = when (key.lowercase()) {
        "subdl" -> R.drawable.brand_subdl
        "refract" -> R.drawable.brand_refract
        else -> null
    }
}

/**
 * The service's mark in [color] (tag "brand_mark_<key>"), its own logo (tag "brand_logo_<key>"), or [letters] when it has
 * neither (tag "brand_letters_<key>").
 */
@Suppress("LongParameterList") // Compose style: optional size, font size and modifier.
@Composable
fun BrandMark(key: String, letters: String, color: Color, size: Dp = 22.dp, fontSize: TextUnit = 11.sp, modifier: Modifier = Modifier) {
    val res = BrandMarks.of(key)
    val logo = BrandMarks.logo(key)
    if (res == null && logo != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(logo), contentDescription = null,
        modifier = modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).testTag("brand_logo_${key.lowercase()}"))
    else if (res != null) Icon(ImageVector.vectorResource(res), contentDescription = null, tint = color,
        modifier = modifier.size(size).testTag("brand_mark_${key.lowercase()}"))
    else Text(letters, color = color, fontSize = fontSize, fontWeight = FontWeight.Black, modifier = modifier.testTag("brand_letters_${key.lowercase()}"))
}
