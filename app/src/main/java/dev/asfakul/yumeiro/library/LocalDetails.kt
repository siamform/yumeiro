/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.library

import android.content.Context
import dev.asfakul.yumeiro.network.NetworkClient
import dev.asfakul.yumeiro.online.anime.AniList
import dev.asfakul.yumeiro.online.anime.MyAnimeList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Issue #91: "Find details" for a local title. Searches AniList (no key needed) or MyAnimeList (signed in, or the
 * app's client id) only when the user asks; each search is one request and the match the user picks is saved with the
 * title, so its poster, banner, description, genres and episode names work offline afterwards.
 */
object LocalDetails {
    enum class Source { ANILIST, MAL }

    data class Match(
        val source: Source, val id: Int, val title: String, val cover: String?, val banner: String?,
        val description: String?, val genres: List<String>, val year: Int?, val status: String?, val episodes: Int?,
        val episodeNames: Map<Int, String> = emptyMap(),
    )

    class NoAccess : Exception("MyAnimeList needs you to sign in first (Settings → Tracking).")

    private const val ANILIST_QUERY = """query (${'$'}q: String) { Page(perPage: 12) { media(search: ${'$'}q, type: ANIME, sort: SEARCH_MATCH) {
        id title { romaji english } coverImage { large } bannerImage description(asHtml: false) genres seasonYear status episodes
        streamingEpisodes { title } } } }"""

    suspend fun search(context: Context, source: Source, query: String): List<Match> = withContext(Dispatchers.IO) {
        val q = query.trim().take(80).takeIf { it.length >= 2 } ?: return@withContext emptyList()
        val app = context.applicationContext
        val client = NetworkClient.get(app)
        when (source) {
            Source.ANILIST -> AniList.graphqlOrThrow(client, ANILIST_QUERY, JSONObject().put("q", q), null)?.let(::parseAniList).orEmpty()
            Source.MAL -> {
                val token = MyAnimeList.validToken(app, client)
                val cid = MyAnimeList.clientId()
                if (token == null && cid.isBlank()) throw NoAccess()
                val url = "https://api.myanimelist.net/v2/anime".toHttpUrl().newBuilder().addQueryParameter("q", q).addQueryParameter("limit", "12")
                    .addQueryParameter("fields", "synopsis,genres,main_picture,start_date,status,num_episodes").build()
                val req = Request.Builder().url(url).also { b -> if (token != null) b.header("Authorization", "Bearer $token") else b.header("X-MAL-CLIENT-ID", cid) }.build()
                client.newCall(req).execute().use { r ->
                    if (r.code == 401 || r.code == 403) throw NoAccess()
                    if (!r.isSuccessful) throw java.io.IOException("MyAnimeList answered ${r.code}")
                    parseMal(JSONObject(r.body.string()))
                }
            }
        }
    }

    /** AniList `data` → matches. Pure. */
    internal fun parseAniList(data: JSONObject): List<Match> {
        val media = data.optJSONObject("Page")?.optJSONArray("media") ?: return emptyList()
        return (0 until media.length()).mapNotNull { i ->
            val m = media.optJSONObject(i) ?: return@mapNotNull null
            val id = m.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            val t = m.optJSONObject("title")
            val title = t?.optString("english").takeUnless { it.isNullOrBlank() || it == "null" } ?: t?.optString("romaji").orEmpty()
            Match(
                Source.ANILIST, id, title, m.optJSONObject("coverImage")?.str("large"), m.str("bannerImage"),
                m.str("description")?.let(::plain), strings(m.optJSONArray("genres")), m.optInt("seasonYear").takeIf { it > 0 },
                m.str("status")?.let(::status), m.optInt("episodes").takeIf { it > 0 }, episodeNames(m.optJSONArray("streamingEpisodes")),
            )
        }
    }

    /** MAL `/v2/anime?q=` → matches. Pure. */
    internal fun parseMal(o: JSONObject): List<Match> {
        val data = o.optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).mapNotNull { i ->
            val n = data.optJSONObject(i)?.optJSONObject("node") ?: return@mapNotNull null
            val id = n.optInt("id").takeIf { it > 0 } ?: return@mapNotNull null
            val genres = n.optJSONArray("genres")?.let { g -> (0 until g.length()).mapNotNull { g.optJSONObject(it)?.str("name") } }.orEmpty()
            Match(
                Source.MAL, id, n.optString("title"), n.optJSONObject("main_picture")?.let { it.str("large") ?: it.str("medium") }, null,
                n.str("synopsis"), genres, n.str("start_date")?.take(4)?.toIntOrNull(), n.str("status")?.let(::status), n.optInt("num_episodes").takeIf { it > 0 },
            )
        }
    }

    /** "Episode 3 - The Name" (AniList streaming episodes) → 3 to "The Name". Pure. */
    internal fun episodeNames(a: JSONArray?): Map<Int, String> {
        if (a == null) return emptyMap()
        return (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.str("title")?.let { EP_NAME.find(it) }?.let { m -> m.groupValues[1].toInt() to m.groupValues[2].trim() } }
            .distinctBy { it.first }.toMap()
    }

    /** [t] with match [m] applied: its details replace the old ones; name, folder and files stay. Pure. */
    fun apply(t: LocalLibrary.Title, m: Match): LocalLibrary.Title = t.copy(
        cover = m.cover ?: t.cover, banner = m.banner ?: t.banner, description = m.description ?: t.description,
        genres = m.genres.ifEmpty { t.genres }, year = m.year ?: t.year, status = m.status ?: t.status,
        anilistId = if (m.source == Source.ANILIST) m.id else t.anilistId, malId = if (m.source == Source.MAL) m.id else t.malId,
        episodeNames = m.episodeNames.ifEmpty { t.episodeNames },
    )

    private fun JSONObject.str(k: String): String? = optString(k).takeUnless { isNull(k) || it.isBlank() || it == "null" }
    private fun strings(a: JSONArray?) = a?.let { g -> (0 until g.length()).map { g.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
    private val EP_NAME = Regex("""(?i)^\s*episode\s+(\d+)\s*[-–:]\s*(.+)$""")
    private val BR = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("<[^>]+>")
    private fun plain(s: String) = s.replace(BR, "\n").replace(TAG, "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&lt;", "<").replace("&gt;", ">").trim()
    private fun status(s: String) = when (s.uppercase()) {
        "FINISHED", "FINISHED_AIRING" -> "Completed"; "RELEASING", "CURRENTLY_AIRING" -> "Ongoing"
        "NOT_YET_RELEASED", "NOT_YET_AIRED" -> "Not yet aired"; "CANCELLED" -> "Cancelled"; "HIATUS" -> "On hiatus"; else -> null
    }
}
