/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.websites

import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageData
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import dev.asfakul.yumeiro.sources.BridgeIds
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Item 33: one website the user added, as a source. Home rows are the site's front page and its
 * category menu; search uses the site's own search; a title page becomes a movie or a series (its
 * episode blocks); playing follows the page's player links through [SitePlay].
 *
 * Title ids are the site's own page links. Episode data is a small JSON ([Play]) with that
 * episode's links, so no page is fetched twice.
 */
class WebsiteProvider(val profile: SiteProbe.Profile, displayName: String) : MainAPI() {
    override var name = displayName
    override var mainUrl = profile.base
    override var lang = "all"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries, TvType.Others)

    init { sourcePlugin = WebsiteSources.PLUGIN_PREFIX + SiteText.bare(SiteText.host(profile.base).orEmpty()) }

    override val mainPage = listOf(MainPageData(dev.asfakul.yumeiro.l10n.tr(dev.asfakul.yumeiro.R.string.ws_latest, "Latest"), profile.base + "/")) + profile.groups.map { MainPageData(it.name, it.url) }

    /** What `loadLinks` gets: the title page and, for an episode, that episode's links. */
    @Serializable
    data class Play(val page: String, val links: List<SiteLinks.Link> = emptyList())

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = SiteProbe.pageUrl(profile, request.data, page) ?: return newHomePageResponse(request.name, emptyList(), false)
        val cards = SiteCards.parse(SiteHttp.fetch(url, profile.base), url)
        return newHomePageResponse(request.name, cards.map { it.toResult() }, cards.isNotEmpty() && profile.kind == SiteProbe.Kind.WORDPRESS)
    }

    override suspend fun search(query: String, page: Int): SearchResponseList {
        val listing = SiteProbe.searchUrl(profile, query)
        val url = listing?.let { SiteProbe.pageUrl(profile, it, page) }
        // A site without a search box: its front page, filtered by the words.
        val cards = if (url != null) SiteCards.parse(SiteHttp.fetch(url, profile.base), url)
        else if (page <= 1) SiteCards.parse(SiteHttp.fetch(profile.base + "/", profile.base), profile.base + "/").filter { it.title.contains(query.trim(), true) }
        else emptyList()
        return newSearchResponseList(cards.map { it.toResult() }, url != null && cards.isNotEmpty())
    }

    override suspend fun search(query: String): List<SearchResponse> = search(query, 1).items

    override suspend fun load(url: String): LoadResponse {
        val page = BridgeIds.unfix(mainUrl, url).let { if (it.startsWith("http")) it else "$mainUrl/$it" }
        val d = SiteDetail.parse(SiteHttp.fetch(page, profile.base), page)
        if (d.episodes.isEmpty()) {
            return newMovieLoadResponse(d.title, page, TvType.Movie, json.encodeToString(Play(page))) { fill(d) }
        }
        val eps = d.episodes.map { e ->
            newEpisode(json.encodeToString(Play(page, e.links))) { name = e.name; episode = e.number; season = d.season }
        }
        return newTvSeriesLoadResponse(d.title, page, TvType.TvSeries, eps) { fill(d) }
    }

    private fun LoadResponse.fill(d: SiteDetail.Detail) {
        posterUrl = d.poster; plot = d.plot; year = d.year
    }

    override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        val raw = BridgeIds.unfix(mainUrl, data)
        val play = runCatching { json.decodeFromString<Play>(raw) }.getOrElse { Play(raw) }
        val links = play.links.ifEmpty { SiteLinks.of(SiteHttp.fetch(play.page, profile.base), play.page) }
        return SitePlay(name, play.page).run(links, subtitleCallback, callback)
    }

    private fun SiteCards.Card.toResult(): SearchResponse = newMovieSearchResponse(title, url, TvType.Movie) { posterUrl = poster }

    companion object {
        internal val json = Json { ignoreUnknownKeys = true }
    }
}
