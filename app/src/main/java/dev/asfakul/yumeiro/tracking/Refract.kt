/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.tracking

import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import android.content.Context
import dev.asfakul.yumeiro.online.OnlineSettings
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * r53 item 10: Refract (getrefract.app, films / shows / anime tracker) alongside Trakt. The user creates a personal
 * key (`rfk_…`, scopes profile:read + library:read + history:write) in the Refract app (Integrations → Access and connected apps)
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

    /** Base URLs; a device test points them at a local server. */
    internal data class Hosts(val api: String = "https://getrefract.app", val cinemeta: String = "https://v3-cinemeta.strem.io")
    @Volatile internal var hosts = Hosts()

    fun key(): String? = OnlineSettings.secret(KEY)
    fun user(): String? = OnlineSettings.secret(USER)
    val signedIn: Boolean get() = !key().isNullOrBlank()

    enum class Sent { ADDED, NOT_FOUND, SIGNED_OUT, REJECTED }

    /** What was watched: a film ([episode] null) or an episode, with the ids the source gave. */
    data class Play(val title: String, val year: Int?, val season: Int?, val episode: Int?, val tmdb: Int? = null, val imdb: String? = null)

    sealed interface KeyCheck {
        data class Valid(val name: String) : KeyCheck
        data object Rejected : KeyCheck
        data class Unreachable(val reason: String) : KeyCheck
    }

    /** Pure → unit tested: a pasted key looks like a Refract personal key. */
    fun looksLikeKey(s: String): Boolean = s.trim().let { it.startsWith("rfk_") && it.length in 12..512 && it.none { c -> c.isWhitespace() } }

    /** Checks [raw] with Refract and saves it (blocking). */
    fun link(context: Context, client: OkHttpClient, raw: String): KeyCheck {
        val key = raw.trim()
        val (code, body) = if (looksLikeKey(key)) RefractApi.call(client, RefractApi.req("/v1/me", key).get().build()) else 401 to ""
        val name = if (code in 200..299) RefractApi.memberName(body) ?: "Refract" else null
        if (name != null) { OnlineSettings.setSecret(context, KEY, key); OnlineSettings.setSecret(context, USER, name) }
        return when {
            name != null -> KeyCheck.Valid(name)
            code == 401 || code == 403 -> KeyCheck.Rejected
            code == -1 -> KeyCheck.Unreachable(tr(R.string.tk_couldnt_reach_2, "Couldn't reach Refract. Check the connection and try again."))
            else -> KeyCheck.Unreachable(tr(R.string.tk_answered_try_later_2, "Refract answered %1\$s. Try again in a moment.", code))
        }
    }

    fun signOut(context: Context) = listOf(KEY, USER).forEach { OnlineSettings.setSecret(context, it, null) }

    /** HTTP code to [Sent]; 429 / 5xx / no network throw (TrackerHttp.check) so the caller retries later (IG-10). */
    private fun sent(code: Int): Sent {
        TrackerHttp.check("Refract", code)
        return when (code) { 401 -> Sent.SIGNED_OUT; 404 -> Sent.NOT_FOUND; in 200..299 -> Sent.ADDED; else -> Sent.REJECTED }
    }

    /** Logs a watched film or episode on Refract (blocking). */
    fun watched(client: OkHttpClient, play: Play): Sent {
        val key = key()?.takeIf { it.isNotBlank() }
        val ref = key?.let { RefractApi.reference(client, play) }
        val found = if (key != null && ref != null) find(client, key, ref, play) else null
        val target = found?.second
        return when {
            key == null -> Sent.SIGNED_OUT
            found == null -> Sent.NOT_FOUND
            target == null -> found.first.takeIf { it != Sent.ADDED } ?: Sent.NOT_FOUND
            else -> mark(client, key, target, play.episode == null)
        }
    }

    /** `/v1/search` for [ref] = (id type, id): the answer and, when found, the Refract place. */
    private fun find(client: OkHttpClient, key: String, ref: Pair<String, String>, play: Play): Pair<Sent, RefractApi.Target?> {
        val (code, body) = RefractApi.call(client, RefractApi.req(RefractApi.searchPath(ref.first, ref.second, play.season, play.episode), key).get().build())
        val s = sent(code)
        return s to (if (s == Sent.ADDED) RefractApi.parseSearch(body) else null)
    }

    private fun mark(client: OkHttpClient, key: String, target: RefractApi.Target, movie: Boolean): Sent {
        val s = target.season; val n = target.number
        val code = when {
            // One key per film and day: a retry of the same play is not logged twice.
            movie -> RefractApi.call(client, RefractApi.req("/v1/history/movies", key)
                .header("Idempotency-Key", RefractApi.movieLogKey(target.id))
                .post(JSONObject().put("movie_id", target.id).toString().toRequestBody(JSON)).build()).first
            s == null || n == null -> 404
            else -> RefractApi.call(client, RefractApi.req("/v1/history/episodes/${target.id}/$s/$n", key).put("{}".toRequestBody(JSON)).build()).first
        }
        return sent(code)
    }

    /**
     * Logs [play] and returns a short note for the tracking log. Signed out / refused throw (B18): the play is not
     * counted as sent and is tried again later, as Trakt's.
     */
    fun record(client: OkHttpClient, play: Play): String = when (watched(client, play)) {
        Sent.ADDED -> play.episode?.let { tr(R.string.tk_service_episode, "%1\$s episode %2\$s", "Refract", it) } ?: tr(R.string.tk_service_movie, "%1\$s movie", "Refract")
        Sent.NOT_FOUND -> tr(R.string.tk_not_found_on, "not found on Refract, not sent")
        Sent.SIGNED_OUT -> error(tr(R.string.tk_refract_key_gone, "Refract key no longer works. Add it again in Tracking"))
        Sent.REJECTED -> error(tr(R.string.tk_didnt_accept, "Refract didn't accept it"))
    }
}
