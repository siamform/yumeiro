/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.tracking

import android.content.Context
import dev.asfakul.yumeiro.BuildConfig
import dev.asfakul.yumeiro.online.OnlineSettings
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID

/**
 * r53 item 10: Refract (getrefract.app, films / shows / anime tracker) alongside Trakt. The user creates a personal
 * key (`rfk_…`, scopes profile:read + history:write) in the Refract app (Integrations → Access and connected apps)
 * and pastes it here; it is checked with `GET /v1/me` and stored encrypted, sent only to Refract. Watched episodes
 * and films are logged like Trakt's: the title is found by its TMDB / IMDb id (`/v1/search/{tmdb|imdb}/{id}`), or,
 * when the source has neither, by a key-free Cinemeta title search for its IMDb id (title and year must agree);
 * then `PUT /v1/history/episodes/{id}/{season}/{number}` or `POST /v1/history/movies`.
 * API contract: https://getrefract.app/v1/openapi.json (format only; no code taken).
 */
object Refract {
    const val KEY_PAGE = "https://getrefract.app/developers/quickstart"
    private const val KEY = "refract_key"
    private const val USER = "refract_user"
    private val JSON = "application/json".toMediaType()
    private val IMDB_ID = Regex("tt\\d{5,10}")

    /** Base URLs; a device test points them at a local server. */
    internal data class Hosts(val api: String = "https://getrefract.app", val cinemeta: String = "https://v3-cinemeta.strem.io")
    @Volatile internal var hosts = Hosts()

    fun key(): String? = OnlineSettings.secret(KEY)
    fun user(): String? = OnlineSettings.secret(USER)
    val signedIn: Boolean get() = !key().isNullOrBlank()

    enum class Sent { ADDED, NOT_FOUND, SIGNED_OUT, REJECTED }

    sealed interface KeyCheck {
        data class Valid(val name: String) : KeyCheck
        data object Rejected : KeyCheck
        data class Unreachable(val reason: String) : KeyCheck
    }

    /** Pure → unit tested: a pasted key looks like a Refract personal key. */
    fun looksLikeKey(s: String): Boolean = s.trim().let { it.startsWith("rfk_") && it.length in 12..512 && it.none { c -> c.isWhitespace() } }

    /** Pure → unit tested: the name to show for `/v1/me`. */
    internal fun memberName(body: String): String? = runCatching {
        val o = JSONObject(body)
        o.optString("display_name").takeIf { it.isNotBlank() && it != "null" } ?: o.optString("username").takeIf { it.isNotBlank() && it != "null" }
    }.getOrNull()

    private fun req(path: String, key: String) = Request.Builder().url(hosts.api + path)
        .header("Authorization", "Bearer $key").header("Accept", "application/json").header("User-Agent", "Yumeiro/${BuildConfig.VERSION_NAME}")

    private fun call(client: OkHttpClient, r: Request): Pair<Int, String> =
        runCatching { client.newCall(r).execute().use { it.code to it.body.string() } }.getOrElse { -1 to "" }

    /** Checks [raw] with Refract and saves it (blocking). */
    fun link(context: Context, client: OkHttpClient, raw: String): KeyCheck {
        val key = raw.trim()
        if (!looksLikeKey(key)) return KeyCheck.Rejected
        val (code, body) = call(client, req("/v1/me", key).get().build())
        return when {
            code in 200..299 -> {
                val name = memberName(body) ?: "Refract"
                OnlineSettings.setSecret(context, KEY, key); OnlineSettings.setSecret(context, USER, name)
                KeyCheck.Valid(name)
            }
            code == 401 || code == 403 -> KeyCheck.Rejected
            else -> KeyCheck.Unreachable(if (code == -1) "Couldn't reach Refract. Check the connection and try again." else "Refract answered $code. Try again in a moment.")
        }
    }

    fun signOut(context: Context) = listOf(KEY, USER).forEach { OnlineSettings.setSecret(context, it, null) }

    /** Pure → unit tested: the search path for a title or an episode by another service's id. */
    internal fun searchPath(idType: String, id: String, season: Int?, episode: Int?): String {
        val b = (hosts.api + "/v1/search/$idType/$id").toHttpUrl().newBuilder()
        if (episode == null) b.addQueryParameter("type", "movie")
        else {
            b.addQueryParameter("type", "episode").addQueryParameter("number", episode.toString())
            if (season != null) b.addQueryParameter("season", season.toString()) else b.addQueryParameter("numbering", "absolute")
        }
        return b.build().toString().removePrefix(hosts.api)
    }

    /** A movie's or an episode's place on Refract. */
    internal data class Target(val id: String, val season: Int?, val number: Int?)

    /** Pure → unit tested: reads a `/v1/search` answer (`{data:[Work | SearchEpisode]}`). */
    internal fun parseSearch(body: String): Target? = runCatching {
        val d = JSONObject(body).optJSONArray("data")?.optJSONObject(0) ?: return null
        if (d.optString("type") == "episode") {
            val id = d.optJSONObject("show")?.optJSONObject("ids")?.optString("refract")?.takeIf { it.isNotBlank() } ?: return null
            val e = d.optJSONObject("episode") ?: return null
            Target(id, e.optInt("season"), e.optInt("number").takeIf { it > 0 } ?: return null)
        } else d.optJSONObject("ids")?.optString("refract")?.takeIf { it.isNotBlank() }?.let { Target(it, null, null) }
    }.getOrNull()

    /** Pure → unit tested: the Cinemeta hit for [title] / [year] (alike enough, year within one), its IMDb id. */
    internal fun pickImdb(hits: List<dev.asfakul.yumeiro.sources.lookup.StreamLookup.Hit>, title: String, year: Int?): String? {
        val t = dev.asfakul.yumeiro.tracking.v2.TrackMatch.clean(title)
        return hits.filter { year == null || it.year == null || kotlin.math.abs(it.year - year) <= 1 }
            .map { it to dev.asfakul.yumeiro.tracking.v2.TrackMatch.similarity(t, it.name) }
            .filter { it.second >= TitleTrack.MIN_AUTO }.maxByOrNull { it.second }?.first?.imdb
    }

    private fun imdbByTitle(client: OkHttpClient, title: String, year: Int?, show: Boolean): String? {
        val kind = if (show) "series" else "movie"
        val q = java.net.URLEncoder.encode(title.trim().take(80), "UTF-8").replace("+", "%20")
        val body = runCatching {
            client.newCall(Request.Builder().url("${hosts.cinemeta}/catalog/$kind/top/search=$q.json").build()).execute().use { if (it.isSuccessful) it.body.string() else null }
        }.getOrNull() ?: return null
        return pickImdb(dev.asfakul.yumeiro.sources.lookup.StreamLookup.cinemetaHits(body, kind), title, year)
    }

    /**
     * Logs a watched film ([episode] null) or episode. Throws on 429 / 5xx / no network so the caller retries later
     * (IG-10), as for Trakt.
     */
    fun watched(context: Context, client: OkHttpClient, title: String, year: Int?, season: Int?, episode: Int?, tmdb: Int? = null, imdb: String? = null): Sent {
        val key = key()?.takeIf { it.isNotBlank() } ?: return Sent.SIGNED_OUT
        val ref = when {
            tmdb != null && tmdb > 0 -> "tmdb" to tmdb.toString()
            imdb != null && imdb.trim().matches(IMDB_ID) -> "imdb" to imdb.trim()
            else -> imdbByTitle(client, title, year, episode != null)?.let { "imdb" to it }
        } ?: return Sent.NOT_FOUND
        val (sc, sb) = call(client, req(searchPath(ref.first, ref.second, season, episode), key).get().build())
        TrackerHttp.check("Refract", sc)
        if (sc == 401) return Sent.SIGNED_OUT
        if (sc == 404) return Sent.NOT_FOUND
        if (sc !in 200..299) return Sent.REJECTED
        val target = parseSearch(sb) ?: return Sent.NOT_FOUND
        val (code, _) = if (episode == null) {
            // One key per film and day: a retry of the same play is not logged twice.
            val idem = UUID.nameUUIDFromBytes("${target.id}|${java.time.LocalDate.now()}".toByteArray()).toString()
            call(client, req("/v1/history/movies", key).header("Idempotency-Key", idem)
                .post(JSONObject().put("movie_id", target.id).toString().toRequestBody(JSON)).build())
        } else {
            val s = target.season ?: return Sent.NOT_FOUND
            val n = target.number ?: return Sent.NOT_FOUND
            call(client, req("/v1/history/episodes/${target.id}/$s/$n", key).put("{}".toRequestBody(JSON)).build())
        }
        TrackerHttp.check("Refract", code)
        return when {
            code == 401 -> Sent.SIGNED_OUT
            code == 404 -> Sent.NOT_FOUND
            code in 200..299 -> Sent.ADDED
            else -> Sent.REJECTED
        }
    }
}
