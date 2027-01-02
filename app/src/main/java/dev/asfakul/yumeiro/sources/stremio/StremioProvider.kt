/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.stremio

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
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.newExtractorLink
import dev.asfakul.yumeiro.sources.stremio.StremioAddons.bool
import dev.asfakul.yumeiro.sources.stremio.StremioAddons.str
import dev.asfakul.yumeiro.sources.stremio.StremioAddons.strings
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

// Precompiled once (never during composition, scrolling or per call): see docs/STABILITY-R15.md.
private val RX_STREMIOPROVIDER_1 = Regex("""(2160|1440|1080|720|576|480|360)[pP]""")

/**
 * One Stremio catalog add-on as a [MainAPI]. Item URLs are `<type>/<id>`; episode data is
 * `<type>/<videoId>`. Streams and subtitles are gathered from every installed add-on that
 * answers that type and id prefix.
 */
class StremioProvider(private val addon: StremioAddons.Addon, displayName: String) : MainAPI() {
    override var name = displayName
    override var mainUrl = addon.base
    override var lang = "all"
    override val hasMainPage = true
    override val supportedTypes = addon.types.map(::tvType).toSet().ifEmpty { setOf(TvType.Movie, TvType.TvSeries) }

    init { sourcePlugin = "yumeiro-bridge:stremio:" + addon.id }

    /** SEARCH-CAP-2: true when this add-on has no search catalog, so search runs on its catalog pages here. */
    val searchesLocally: Boolean get() = addon.catalogs.none { it.searchable }

    override val mainPage = addon.catalogs.filter { !it.requiresExtra }
        .map { MainPageData("${it.name} · ${it.type.replaceFirstChar(Char::titlecase)}", "${it.type}/${it.id}") }

    private val pageSize = ConcurrentHashMap<String, Int>()

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val (type, id) = request.data.split("/", limit = 2)
        val step = pageSize[request.data] ?: 0
        val skip = if (page <= 1) "" else "/skip=${(page - 1) * step.coerceAtLeast(1)}"
        if (page > 1 && step == 0) return newHomePageResponse(request.name, emptyList(), false)
        val metas = catalog(type, id, skip)
        if (page <= 1) pageSize[request.data] = metas.size
        return newHomePageResponse(request.name, metas.map { it.toResult() }, metas.isNotEmpty() && page < 50)
    }

    override suspend fun search(query: String, page: Int): SearchResponseList {
        if (page > 1) return newSearchResponseList(emptyList(), false)
        val q = "/search=" + URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        val searchable = addon.catalogs.filter { it.searchable }
        if (searchable.isEmpty() && dev.asfakul.yumeiro.FeatureFlags.isOn(dev.asfakul.yumeiro.FeatureFlags.Flag.STREMIO_LOCAL_INDEX)) {
            return newSearchResponseList(localIndex.search(query) { indexPages() }.map { it.toResult() }, false)
        }
        val results = coroutineScope {
            searchable.map { c -> async { runCatching { catalog(c.type, c.id, q) }.getOrDefault(emptyList()) } }.awaitAll()
        }.flatten().distinctBy { it.str("id") }
        return newSearchResponseList(results.map { it.toResult() }, false)
    }

    /**
     * SEARCH-CAP-2 (A0): an add-on with catalogs but no search catalog. Its browsable catalogs (first
     * [StremioIndex.PAGES] pages each) are read once, kept for [StremioIndex.TTL_MS], and searched here.
     */
    private val localIndex = StremioIndex()

    private suspend fun indexPages(): List<JsonObject> = coroutineScope {
        addon.catalogs.filter { !it.requiresExtra }.take(StremioIndex.MAX_CATALOGS).map { c ->
            async {
                val out = ArrayList<JsonObject>()
                var skip = 0
                for (p in 0 until StremioIndex.PAGES) {
                    val page = withTimeoutOrNull(10_000) { runCatching { catalog(c.type, c.id, if (skip == 0) "" else "/skip=$skip") }.getOrNull() }.orEmpty()
                    if (page.isEmpty()) break
                    out += page
                    skip += page.size
                }
                out
            }
        }.awaitAll().flatten()
    }

    override suspend fun search(query: String): List<SearchResponse> = search(query, 1).items

    override suspend fun load(url: String): LoadResponse {
        // N4-2: search/home hand back "$mainUrl/<type>/<id>" (CloudStream fixUrl).
        val (type, id) = dev.asfakul.yumeiro.sources.BridgeIds.unfix(mainUrl, url).split("/", limit = 2)
        val meta = metaFor(type, id) ?: JsonObject(mapOf("id" to JsonPrimitive(id), "name" to JsonPrimitive(id)))
        val title = meta.str("name") ?: id
        val videos = StremioLinkRules.objects(meta["videos"]) // BUG-018: a bad entry is skipped
        val year = meta.str("releaseInfo")?.take(4)?.toIntOrNull() ?: meta.str("year")?.take(4)?.toIntOrNull()
        val tags = meta.strings("genres").ifEmpty { meta.strings("genre") }
        val tv = tvType(type)
        val r = buildLoad(meta, url, type, id, title, videos, year, tags, tv)
        // SEARCH-CAP-3 (A0): the ids other add-ons look titles up by (Nuvio: TMDB, stream-only Stremio: IMDb).
        with(LoadResponse) {
            StremioIndex.imdbOf(id, meta.str("imdb_id"))?.let { r.addImdbId(it) }
            (meta["moviedb_id"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }?.let { r.addTMDbId(it.toString()) }
        }
        return r
    }

    private suspend fun buildLoad(meta: JsonObject, url: String, type: String, id: String, title: String, videos: List<JsonObject>, year: Int?, tags: List<String>, tv: TvType): LoadResponse {
        return if (videos.isEmpty() || type == "movie") {
            newMovieLoadResponse(title, url, tv, "$type/$id") {
                posterUrl = meta.str("poster"); backgroundPosterUrl = meta.str("background")
                plot = meta.str("description"); this.year = year; this.tags = tags
                meta.str("imdbRating")?.toDoubleOrNull()?.let { this.score = com.lagradost.cloudstream3.Score.from10(it) }
            }
        } else {
            val eps = videos.sortedWith(compareBy({ it.num("season") ?: 0 }, { it.num("episode") ?: 0 })).mapIndexed { i, v ->
                newEpisode("$type/${v.str("id")}") {
                    name = v.str("title") ?: v.str("name")
                    season = v.num("season")
                    episode = v.num("episode") ?: (i + 1)
                    posterUrl = v.str("thumbnail")
                    description = v.str("overview") ?: v.str("description")
                }
            }
            newTvSeriesLoadResponse(title, url, tv, eps) {
                posterUrl = meta.str("poster"); backgroundPosterUrl = meta.str("background")
                plot = meta.str("description"); this.year = year; this.tags = tags
                meta.str("imdbRating")?.toDoubleOrNull()?.let { this.score = com.lagradost.cloudstream3.Score.from10(it) }
            }
        }
    }

    override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        val (type, id) = dev.asfakul.yumeiro.sources.BridgeIds.unfix(mainUrl, data).split("/", limit = 2)
        val ctx = StremioAddons.context()
        val all = StremioAddons.addons.value
        var found = false
        coroutineScope {
            val streamJobs = all.filter { it.supports("stream", type, id) }.map { a ->
                async {
                    val res = withTimeoutOrNull(20_000) { runCatching { StremioAddons.getJson(ctx, "${a.base}/stream/$type/${enc(id)}.json").jsonObject }.getOrNull() }
                    a to StremioLinkRules.streams(a.name, res)
                }
            }
            val subJobs = all.filter { it.supports("subtitles", type, id) }.map { a ->
                async {
                    withTimeoutOrNull(15_000) { runCatching { StremioAddons.getJson(ctx, "${a.base}/subtitles/$type/${enc(id)}.json").jsonObject }.getOrNull() }
                        ?.let { StremioLinkRules.subtitles(it["subtitles"]) }.orEmpty()
                }
            }
            for ((a, streams) in streamJobs.awaitAll()) {
                for (l in streams) {
                    callback(newExtractorLink(a.name, l.label, l.url, l.type) {
                        this.headers = l.headers
                        quality = l.quality
                    })
                    l.subtitles.forEach { (lang, u) -> subtitleCallback(SubtitleFile(lang, u)) }
                    found = true
                }
            }
            subJobs.awaitAll().flatten().forEach { (lang, u) -> subtitleCallback(SubtitleFile(lang, u)) }
        }
        return found
    }

    private suspend fun catalog(type: String, id: String, extra: String): List<JsonObject> {
        val res = StremioAddons.getJson(StremioAddons.context(), "${addon.base}/catalog/$type/${enc(id)}$extra.json").jsonObject
        // BUG-018: an entry that is not an object is skipped, not the whole page.
        return StremioLinkRules.objects(res["metas"])
    }

    /** Meta from this add-on when it can, otherwise from any add-on that answers the id. */
    private suspend fun metaFor(type: String, id: String): JsonObject? {
        val candidates = listOf(addon) + StremioAddons.addons.value.filter { it.manifestUrl != addon.manifestUrl }
        for (a in candidates.filter { it.supports("meta", type, id) }) {
            val m = runCatching { StremioAddons.getJson(StremioAddons.context(), "${a.base}/meta/$type/${enc(id)}.json").jsonObject["meta"] as? JsonObject }.getOrNull()
            if (m != null) return m
        }
        return null
    }

    private fun JsonObject.toResult(): SearchResponse {
        val type = str("type") ?: addon.types.firstOrNull() ?: "movie"
        return newMovieSearchResponse(str("name") ?: str("id").orEmpty(), "$type/${str("id")}", tvType(type)) {
            posterUrl = str("poster")
        }
    }

    private fun JsonObject.num(k: String): Int? = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()

    companion object {
        fun tvType(type: String): TvType = when (type.lowercase()) {
            "movie" -> TvType.Movie
            "series" -> TvType.TvSeries
            "anime" -> TvType.Anime
            "tv", "channel" -> TvType.Live
            else -> TvType.Others
        }

        private fun enc(id: String) = URLEncoder.encode(id, "UTF-8").replace("+", "%20")
    }
}

/**
 * BUG-018 (prompt 031): what a Stremio catalog title's add-on answers turn into, with the rules of
 * [StremioStreams.eventsOf]. An entry that is not an object is skipped (before, `jsonObject` threw and `loadLinks` failed
 * for every add-on); a `url` must be `http(s)://` (before, `file:`, `content:` or `intent:` reached the player); a
 * torrent's magnet link is built from its `infoHash`. Subtitles follow the same two rules.
 */
internal object StremioLinkRules {
    data class Link(
        val url: String,
        val label: String,
        val type: ExtractorLinkType,
        val headers: Map<String, String>,
        val quality: Int,
        val subtitles: List<Pair<String, String>>,
    )

    fun objects(e: JsonElement?): List<JsonObject> = (e as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    private fun web(u: String?): String? = u?.trim()?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }

    /** (language, url) of each usable subtitle. */
    fun subtitles(e: JsonElement?): List<Pair<String, String>> =
        objects(e).mapNotNull { o -> web(o.str("url"))?.let { (o.str("lang") ?: "Unknown") to it } }

    fun streams(addonName: String, res: JsonObject?): List<Link> = objects(res?.get("streams")).mapNotNull { s ->
        val given = s.str("url")
        // T-1: torrent add-ons (Torrentio and the like) send only infoHash; it becomes a magnet link with the add-on's
        // "tracker:" sources, so it can be downloaded through TorrServer like other torrents. YouTube ids are still skipped.
        val url = if (given != null) web(given) else s.str("infoHash")?.let { h ->
            val trackers = (s["sources"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                .filter { it.startsWith("tracker:") }.map { it.removePrefix("tracker:") }
            dev.asfakul.yumeiro.stream.LinkHosts.magnetFromHash(h, s.str("title")?.substringBefore('\n'), trackers, (s["fileIdx"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull())
        }
        url ?: return@mapNotNull null
        val label = listOfNotNull(s.str("name"), s.str("title") ?: s.str("description")).joinToString(" · ").replace("\n", " ").ifBlank { addonName }
        val headers = ((s["behaviorHints"] as? JsonObject)?.get("proxyHeaders") as? JsonObject)?.get("request")
            ?.let { h -> (h as? JsonObject)?.mapValues { (_, v) -> (v as? JsonPrimitive)?.contentOrNull.orEmpty() } }.orEmpty()
        Link(
            url = url,
            label = label.take(160),
            type = when {
                url.startsWith("magnet:", true) -> ExtractorLinkType.MAGNET
                url.contains(".m3u8", true) -> ExtractorLinkType.M3U8
                url.contains(".mpd", true) -> ExtractorLinkType.DASH
                else -> ExtractorLinkType.VIDEO
            },
            headers = headers,
            quality = RX_STREMIOPROVIDER_1.find(label)?.groupValues?.get(1)?.toIntOrNull() ?: if (label.contains("4k", true)) 2160 else 0,
            subtitles = subtitles(s["subtitles"]),
        )
    }
}
