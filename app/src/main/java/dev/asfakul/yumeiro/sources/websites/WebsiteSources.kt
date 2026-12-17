/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.websites

import android.content.Context
import android.util.Log
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.profiles.ProfileScope
import dev.asfakul.yumeiro.sources.SourceHub
import dev.asfakul.yumeiro.sources.novel.NovelBackends
import dev.asfakul.yumeiro.sources.novel.NovelPlugin
import dev.asfakul.yumeiro.sources.novel.NovelSources
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * Item 33, Universal Web Extension: websites the user added as sources ("Add anything" or
 * Sources → Websites). Each becomes a [WebsiteProvider] in every place a video source shows
 * (browse, search, details, player, history). Kept in filesDir/websites/sites.json per profile
 * (same rules as Stremio add-ons); nothing is pre-installed. Removing a site removes its source.
 */
object WebsiteSources {
    private const val TAG = "WebsiteSources"
    internal const val PLUGIN_PREFIX = "yumeiro-bridge:website:"
    private const val BRIDGE = "websites"

    private val _sites = MutableStateFlow<List<SiteProbe.Profile>>(emptyList())
    val sites: StateFlow<List<SiteProbe.Profile>> = _sites.asStateFlow()

    private val lock = Any()
    @Volatile private var started = false
    @Volatile private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val listSer = ListSerializer(SiteProbe.Profile.serializer())

    private fun file(context: Context) = File(File(context.filesDir, "websites").apply { mkdirs() }, "sites.json")

    internal fun contextOrNull(): Context? = appContext

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        appContext = app
        scope.launch {
            val saved = savedAll(app)
            val (mine, _, gone) = ProfileScope.splitAll(app, ProfileScope.WEBSITES, saved) { it.base }
            synchronized(lock) {
                if (gone.isNotEmpty()) save(app, saved - gone.toSet())
                _sites.update { cur -> (mine + cur).distinctBy { it.base } }
            }
            publish()
        }
    }

    /** Reads [raw]'s home page and adds it as a source. Fails with the reason when it isn't a site with titles. */
    suspend fun add(context: Context, raw: String): Result<SiteProbe.Profile> = withContext(Dispatchers.IO) {
        runCatching {
            if (!started) start(context)
            val url = SiteText.withScheme(raw).let { if (SiteText.host(it) != null && it.count { c -> c == '/' } <= 2) "$it/" else it }
            read(url).also { keep(context, it) }
        }
    }

    /**
     * r55 item 33: reads the site again (a moved domain, a new menu, a new icon) and keeps what the user chose
     * (name, content type, pin). The old entry is replaced when the site now lives at another address.
     */
    suspend fun refresh(context: Context, base: String): Result<SiteProbe.Profile> = withContext(Dispatchers.IO) {
        runCatching {
            val old = _sites.value.firstOrNull { it.base == base } ?: error("Not added")
            val fresh = read("$base/").let { p ->
                p.copy(custom = old.custom, pinned = old.pinned, media = if (old.mediaSet) old.media else p.media, mediaSet = old.mediaSet)
            }
            if (fresh.base != base) remove(context, base)
            keep(context, fresh)
            fresh
        }
    }

    /**
     * The probe of one home page: the plain page first, then (r55 item 33) the page after its scripts ran, for sites
     * that build their lists in the browser. Then the search link is checked with a title from the front page.
     */
    private suspend fun read(url: String): SiteProbe.Profile {
        val (html, finalUrl) = SiteHttp.page(url, null)
        var r = SiteProbe.probe(html, finalUrl)
        var page = html
        var rendered = false
        if (r is SiteProbe.Result.NotASite) {
            val shown = SiteHttp.rendered(finalUrl)
            val again = shown?.let { SiteProbe.probe(it, finalUrl) }
            if (again is SiteProbe.Result.Ok) { r = again; page = shown; rendered = true }
            else if (r.why == SiteProbe.Why.NO_TITLES && SiteProbe.scriptOnly(html)) r = SiteProbe.Result.NotASite(SiteProbe.Why.SCRIPT_ONLY)
        }
        val ok = r as? SiteProbe.Result.Ok ?: error(reason((r as SiteProbe.Result.NotASite).why))
        val p = ok.profile.copy(rendered = rendered)
        return p.copy(search = checkedSearch(p, page, finalUrl))
    }

    /**
     * r55 item 33: the first search link (the site's own box, then the usual shapes) whose results hold a word of a
     * title on the front page; the box's own link when none can be checked. At most [SEARCH_TRIES] pages.
     */
    private suspend fun checkedSearch(p: SiteProbe.Profile, html: String, pageUrl: String): String? {
        val series = p.media != SiteProbe.Media.VIDEO
        val word = SiteCards.parse(html, pageUrl, series).asSequence().flatMap { c -> c.title.split(' ', ':', '-', ',', '(', ')').asSequence() }
            .map { it.trim() }.firstOrNull { w -> w.length >= 5 && w.all(Char::isLetter) } ?: return p.search
        for (candidate in SiteProbe.searchCandidates(html, pageUrl).take(SEARCH_TRIES)) {
            val url = candidate.replace("%s", java.net.URLEncoder.encode(word, "UTF-8"))
            val found = runCatching { SiteCards.parse(SiteHttp.read(p, url), url, series) }.getOrDefault(emptyList())
            if (found.any { it.title.contains(word, true) }) return candidate
        }
        return p.search
    }

    private const val SEARCH_TRIES = 4

    /** r55 item 33: the user's own name for the site (blank = the site's name). */
    fun rename(context: Context, base: String, name: String) = edit(context, base) { it.copy(custom = name.trim().takeIf { n -> n.isNotEmpty() && n != it.name }) }

    /** r55 item 33: open its titles as video, manga or novels (the detection can be wrong). */
    fun setMedia(context: Context, base: String, media: SiteProbe.Media) = edit(context, base) { it.copy(media = media, mediaSet = true) }

    /** r55 item 33: show (or stop showing) the site as a tile in Spaces. */
    fun setPinned(context: Context, base: String, pinned: Boolean) = edit(context, base) { it.copy(pinned = pinned) }

    private fun edit(context: Context, base: String, change: (SiteProbe.Profile) -> SiteProbe.Profile) {
        val cur = _sites.value.firstOrNull { it.base == base } ?: return
        keep(context, change(cur))
    }

    /** The id of a site's manga / novel source (stable across refreshes of the same host). */
    fun idOf(p: SiteProbe.Profile): String = "website:" + SiteText.bare(SiteText.host(p.base).orEmpty())

    /** The site's own "latest" listing, when its menu has one. */
    fun latestOf(p: SiteProbe.Profile): String? = p.groups.firstOrNull { RX_LATEST.containsMatchIn(it.name) }?.url

    private val RX_LATEST = Regex("""\b(?:latest|new|updates?|recent)\b""", RegexOption.IGNORE_CASE)

    fun reason(why: SiteProbe.Why): String = when (why) {
        SiteProbe.Why.BROWSER_CHECK -> tr(R.string.ws_browser_check, "This website shows a browser check first, so Yumeiro can't read its pages yet.")
        SiteProbe.Why.NO_TITLES -> tr(R.string.ws_no_titles, "Yumeiro couldn't find any titles on this website's front page.")
        SiteProbe.Why.SCRIPT_ONLY -> tr(R.string.ws_script_only, "This website builds its pages with scripts Yumeiro can't run, so it can't read its titles.")
    }

    fun noPages(): String = tr(R.string.ws_no_pages, "Yumeiro found no pictures on this chapter's page.")
    fun noText(): String = tr(R.string.ws_no_text, "Yumeiro found no story text on this chapter's page.")

    private fun keep(context: Context, p: SiteProbe.Profile) {
        synchronized(lock) {
            _sites.update { cur -> cur.filterNot { it.base == p.base } + p }
            save(context, savedAll(context).filterNot { it.base == p.base } + p)
        }
        ProfileScope.claim(context, ProfileScope.WEBSITES, p.base)
        publish()
    }

    fun remove(context: Context, base: String) {
        synchronized(lock) {
            if (!ProfileScope.release(context, ProfileScope.WEBSITES, base)) save(context, savedAll(context).filterNot { it.base == base })
            _sites.update { cur -> cur.filterNot { it.base == base } }
        }
        publish()
    }

    private fun savedAll(context: Context): List<SiteProbe.Profile> =
        dev.asfakul.yumeiro.data.SafeJsonFile.read(file(context)) { WebsiteProvider.json.decodeFromString(listSer, it) }.value.orEmpty()

    private fun save(context: Context, list: List<SiteProbe.Profile>) =
        dev.asfakul.yumeiro.data.SafeJsonFile.write(file(context), WebsiteProvider.json.encodeToString(listSer, list.distinctBy { it.base }))

    @Volatile private var apiNames: Map<String, String> = emptyMap()

    /** The name a video site is published under (unique among all video sources), or null before it is published. */
    fun apiName(base: String): String? = apiNames[base]

    private fun publish() {
        val taken = HashSet<String>()
        val all = _sites.value
        val apis = all.filter { it.media == SiteProbe.Media.VIDEO }.map { WebsiteProvider(it, SourceHub.uniqueName(it.shown, null, taken).also(taken::add)) }
        apiNames = apis.associate { it.profile.base to it.name }
        SourceHub.publishVideo(BRIDGE, SourceHub.Ecosystem.WEBSITE, apis)
        // r55 item 33: manga and novel sites open in Yumeiro's own readers, like their other sources.
        val app = appContext
        if (app != null) {
            SourceHub.publishManga(BRIDGE, all.filter { it.media == SiteProbe.Media.MANGA }.map { WebsiteManga(app, it) })
            NovelSources.publishExternal(
                BRIDGE,
                all.filter { it.media == SiteProbe.Media.NOVEL }.map { p ->
                    NovelPlugin(idOf(p), p.shown, p.base, "", "1", p.base, p.icon.orEmpty(), format = NovelBackends.WEBSITE) to WebsiteNovel(p)
                },
            )
        }
        Log.i(TAG, "published ${all.size} websites (${apis.size} video)")
    }
}
