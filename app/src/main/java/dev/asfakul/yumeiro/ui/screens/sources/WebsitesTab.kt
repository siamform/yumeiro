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
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import dev.asfakul.yumeiro.ui.components.DialogTone
import dev.asfakul.yumeiro.ui.components.TsukiDialog
import dev.asfakul.yumeiro.ui.components.YuMenu
import dev.asfakul.yumeiro.ui.components.YuMenuItem
import dev.asfakul.yumeiro.ui.screens.online.ErrorColor
import dev.asfakul.yumeiro.ui.theme.TextPrimary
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

/** r54 item 33: Sources → Websites. Websites the user added as sources; + adds one, each row's menu manages it. */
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
        nav.Header(tr(R.string.ws_title, "Website sources"), tr(R.string.ws_about, "Movie, show, manga and novel websites added as sources")) {
            dev.asfakul.yumeiro.ui.components.AddIconButton(tr(R.string.ws_add, "Add a website"), "hub_websites_add_plus", { addOpen = true })
            dev.asfakul.yumeiro.ui.components.HelpIconButton(tr(R.string.ws_help_title, "About website sources"),
                tr(R.string.ws_help_any, "Add a movie, show, manga or novel website by its address. Yumeiro reads its pages (titles, search, episodes or chapters) and opens them in its own player and readers. Sites behind a browser check, a sign-in, scripts Yumeiro can't run or copy protection (DRM) may not work."),
                "hub_websites_help")
        }
        if (busy) LinearProgressIndicator(color = SpotifyGreen, trackColor = GlassFill, modifier = Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize().testTag("hub_websites"), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item("head") { SectionTitle(tr(R.string.ws_yours, "Your websites"), sites.size.toString()) }
            if (sites.isEmpty()) item("none") { HubEmpty(tr(R.string.ws_none, "No websites yet."), tr(R.string.ws_add, "Add a website") to { addOpen = true }) }
            items(sites, key = { it.base }) { s -> SiteRow(s) }
        }
    }
    if (addOpen) dev.asfakul.yumeiro.ui.components.AddLinkSheet(
        tr(R.string.ws_add, "Add a website"), "https://…", tr(R.string.ws_add_hint, "The website's address, for example example.com"), "hub_websites_add",
        onDismiss = { addOpen = false }, onAdd = { addSite(it) },
    )
}

/**
 * r55 item 33: one added website, managed like an extension: its icon, name, address and content type, and a menu to
 * refresh what Yumeiro learned about it, rename it, change its content type, sign in, pin it to Yumeiro Space,
 * open it in the browser or remove it.
 */
@Composable
private fun SiteRow(s: SiteProbe.Profile) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val host = hostOf(s.base)
    var menu by remember { mutableStateOf(false) }
    var kinds by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var signedIn by remember(host) { mutableStateOf(dev.asfakul.yumeiro.online.web.SiteLogins.has(context, host)) }
    fun changed() = OnlineRepository.clearCaches()
    fun refresh() {
        busy = true
        scope.launch {
            WebsiteSources.refresh(context, s.base)
                .onSuccess { AppMessages.success(context, tr(R.string.updated_2, "Updated") + " · " + it.shown); changed() }
                .onFailure { AppMessages.error(context, OnlineErrors.friendly(it)) }
            busy = false
        }
    }
    HubCard(
        s.shown, host + " · " + mediaLabel(s.media), Modifier.testTag("hub_website_$host"),
        badge = if (signedIn) tr(R.string.signed_in, "Signed in") else null,
        leading = { dev.asfakul.yumeiro.ui.screens.online.ExtensionIcon(s.icon, 40.dp) },
    ) {
        if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), color = SpotifyGreen, strokeWidth = 2.dp)
        else IconButton(onClick = { menu = true }, modifier = Modifier.testTag("hub_website_more_$host")) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.more), tint = TextSecondary)
            YuMenu(expanded = menu, onDismissRequest = { menu = false }, title = s.shown) {
                YuMenuItem(text = { Text(stringResource(R.string.refresh)) }, leadingIcon = { Icon(Icons.Default.Refresh, null) }, onClick = { menu = false; refresh() })
                YuMenuItem(text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; naming = true })
                YuMenuItem(text = { Text(tr(R.string.ws_content_type, "Content type")) }, leadingIcon = { Icon(Icons.Default.Category, null) },
                    trailingIcon = { Text(mediaLabel(s.media), color = TextSecondary) }, onClick = { menu = false; kinds = true }, modifier = Modifier.testTag("hub_website_type_$host"))
                YuMenuItem(
                    text = { Text(if (s.pinned) tr(R.string.ws_unpin, "Remove from Space") else tr(R.string.ws_pin, "Pin to Space")) },
                    leadingIcon = { Icon(Icons.Default.PushPin, null) }, modifier = Modifier.testTag("hub_website_pin_$host"),
                    onClick = { menu = false; WebsiteSources.setPinned(context, s.base, !s.pinned) },
                )
                YuMenuItem(text = { Text(stringResource(R.string.sign_in_to_site)) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Login, null) }, onClick = {
                    menu = false
                    dev.asfakul.yumeiro.online.web.BrowserCheck.openSite(s.base + "/", dev.asfakul.yumeiro.online.web.BrowserCheck.Purpose.LOGIN) { ok ->
                        if (ok) { signedIn = true; changed() }
                    }
                })
                if (signedIn) YuMenuItem(text = { Text(stringResource(R.string.sign_out_of_site)) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null) }, onClick = {
                    menu = false; dev.asfakul.yumeiro.online.web.SiteLogins.remove(context, host); signedIn = false; changed()
                })
                YuMenuItem(text = { Text(stringResource(R.string.open_in_browser)) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) }, onClick = {
                    menu = false
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(s.base + "/")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                })
                YuMenuItem(text = { Text(stringResource(R.string.remove_2), color = ErrorColor) }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = ErrorColor) },
                    onClick = { menu = false; removing = true }, modifier = Modifier.testTag("hub_website_remove_$host"))
            }
            YuMenu(expanded = kinds, onDismissRequest = { kinds = false }, title = tr(R.string.ws_content_type, "Content type")) {
                SiteProbe.Media.entries.forEach { m ->
                    YuMenuItem(
                        text = { Text(mediaLabel(m)) }, modifier = Modifier.testTag("hub_website_type_${m.name.lowercase()}"),
                        trailingIcon = if (m == s.media) ({ Icon(Icons.Default.Check, null, tint = SpotifyGreen) }) else null,
                        onClick = { kinds = false; WebsiteSources.setMedia(context, s.base, m); changed() },
                    )
                }
            }
        }
    }
    if (naming) dev.asfakul.yumeiro.ui.screens.online.InputDialog(
        title = stringResource(R.string.rename), label = stringResource(R.string.name), hint = s.shown, confirm = tr(R.string.save, "Save"), onDismiss = { naming = false },
    ) { text, done -> WebsiteSources.rename(context, s.base, text); done(null); naming = false; changed() }
    if (removing) TsukiDialog(
        tone = DialogTone.DANGER,
        onDismissRequest = { removing = false },
        title = { Text(stringResource(R.string.remove, s.shown), fontWeight = FontWeight.Bold, color = TextPrimary) },
        confirmButton = {
            TextButton(onClick = {
                removing = false
                scope.launch { withContext(Dispatchers.IO) { WebsiteSources.remove(context, s.base) }; changed(); AppMessages.info(context, tr(R.string.removed_2, "Removed %1\$s", s.shown)) }
            }, modifier = Modifier.testTag("hub_website_remove_ok")) { Text(stringResource(R.string.remove_2), color = ErrorColor, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = { removing = false }) { Text(tr(R.string.cancel, "Cancel"), color = TextSecondary) } },
    )
}

private fun mediaLabel(m: SiteProbe.Media) = when (m) {
    SiteProbe.Media.VIDEO -> tr(R.string.movies_shows, "Movies & shows")
    SiteProbe.Media.MANGA -> tr(R.string.manga, "Manga")
    SiteProbe.Media.NOVEL -> tr(R.string.novels, "Novels")
}

private fun hostOf(base: String) = dev.asfakul.yumeiro.sources.websites.SiteText.host(base) ?: base
