/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.space

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.sources.websites.SiteProbe
import dev.asfakul.yumeiro.sources.websites.WebsiteSources
import dev.asfakul.yumeiro.ui.components.Icon
import dev.asfakul.yumeiro.ui.navigation.Screen
import dev.asfakul.yumeiro.ui.theme.yuRound

/**
 * r55 item 33: a website pinned to Yumeiro Space opens as its own source: a video site's latest titles, a manga or
 * novel site as the chosen source of the Manga or Novels page. Null when the site isn't published yet.
 */
internal fun siteRoute(context: Context, site: SiteProbe.Profile): String? = when (site.media) {
    SiteProbe.Media.VIDEO -> WebsiteSources.apiName(site.base)?.let { api ->
        Screen.OnlineRow.route(api, site.shown, tr(R.string.ws_latest, "Latest"), site.base + "/")
    }
    SiteProbe.Media.MANGA -> {
        context.getSharedPreferences("manga_home", 0).edit().putString("source", WebsiteSources.idOf(site)).apply()
        Screen.Manga.route
    }
    SiteProbe.Media.NOVEL -> {
        context.getSharedPreferences("novel_reader", Context.MODE_PRIVATE).edit().putString("source", WebsiteSources.idOf(site)).apply()
        Screen.Novels.route
    }
}

/** The site's own icon on a white tile inside the seal; the globe when it has none or it fails to load. */
@Composable
internal fun SiteGlyph(icon: String?) {
    if (icon.isNullOrBlank()) { Icon(Icons.Default.Language, null, tint = Color.White, modifier = Modifier.fillMaxSize()); return }
    Box(Modifier.fillMaxSize().clip(yuRound(8)).background(Color.White).padding(3.dp), contentAlignment = Alignment.Center) {
        SubcomposeAsyncImage(
            model = icon, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
            error = { Icon(Icons.Default.Language, null, tint = Color(0xFF3A6EA5), modifier = Modifier.fillMaxSize()) },
        )
    }
}
