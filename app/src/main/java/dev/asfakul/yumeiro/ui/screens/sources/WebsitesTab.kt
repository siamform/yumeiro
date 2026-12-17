/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.online.OnlineErrors
import dev.asfakul.yumeiro.online.OnlineRepository
import dev.asfakul.yumeiro.sources.websites.SiteProbe
import dev.asfakul.yumeiro.sources.websites.WebsiteSources
import dev.asfakul.yumeiro.ui.components.AppMessages
import dev.asfakul.yumeiro.ui.components.Icon
import dev.asfakul.yumeiro.ui.theme.GlassFill
import dev.asfakul.yumeiro.ui.theme.SpotifyGreen
import dev.asfakul.yumeiro.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** r54 item 33: Sources → Websites. Websites the user added as sources; + adds one, the bin removes it. */
@Composable
internal fun WebsitesTab(nav: SourcesPageNav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sites by WebsiteSources.sites.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    suspend fun addSite(url: String): Boolean {
        busy = true
        val r = WebsiteSources.add(context, url)
        r.onSuccess { AppMessages.success(context, tr(R.string.ua_website_added, "%1\$s added as a source. Its titles are in Browse and Search", it.name)); OnlineRepository.clearCaches() }
            .onFailure { AppMessages.error(context, OnlineErrors.friendly(it), tr(R.string.retry, "Retry")) { scope.launch { addSite(url) } } }
        busy = false
        return r.isSuccess
    }
    Column(Modifier.fillMaxSize()) {
        nav.Header(tr(R.string.ws_title, "Website sources"), tr(R.string.ws_about, "Movie and show websites added as sources")) {
            dev.asfakul.yumeiro.ui.components.AddIconButton(tr(R.string.ws_add, "Add a website"), "hub_websites_add_plus", { addOpen = true })
            dev.asfakul.yumeiro.ui.components.HelpIconButton(tr(R.string.ws_help_title, "About website sources"),
                tr(R.string.ws_help_any, "Add a movie, show, manga or novel website by its address. Yumeiro reads its pages (titles, search, episodes or chapters) and opens them in its own player and readers. Sites behind a browser check, a sign-in, scripts Yumeiro can't run or copy protection (DRM) may not work."),
                "hub_websites_help")
        }
        if (busy) LinearProgressIndicator(color = SpotifyGreen, trackColor = GlassFill, modifier = Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize().testTag("hub_websites"), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item("head") { SectionTitle(tr(R.string.ws_yours, "Your websites"), sites.size.toString()) }
            if (sites.isEmpty()) item("none") { HubEmpty(tr(R.string.ws_none, "No websites yet."), tr(R.string.ws_add, "Add a website") to { addOpen = true }) }
            items(sites, key = { it.base }) { s ->
                HubCard(s.name, hostOf(s.base) + " · " + kindLabel(s.kind), Modifier.testTag("hub_website_" + hostOf(s.base))) {
                    IconButton(onClick = { scope.launch { withContext(Dispatchers.IO) { WebsiteSources.remove(context, s.base) }; OnlineRepository.clearCaches() } }) {
                        Icon(Icons.Default.Delete, stringResource(R.string.remove_2), tint = TextSecondary)
                    }
                }
            }
        }
    }
    if (addOpen) dev.asfakul.yumeiro.ui.components.AddLinkSheet(
        tr(R.string.ws_add, "Add a website"), "https://…", tr(R.string.ws_add_hint, "The website's address, for example example.com"), "hub_websites_add",
        onDismiss = { addOpen = false }, onAdd = { addSite(it) },
    )
}

private fun hostOf(base: String) = dev.asfakul.yumeiro.sources.websites.SiteText.host(base) ?: base

private fun kindLabel(k: SiteProbe.Kind) = when (k) {
    SiteProbe.Kind.WORDPRESS -> "WordPress"
    SiteProbe.Kind.GENERIC -> tr(R.string.ua_kind_website, "Website")
}
