/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import com.lagradost.cloudstream3.utils.ExtractorLink

// Restructure P2-24a: the online models, split out of OnlineRepository.kt unchanged (online contract step 1, "split out
// first"). P2-24c: moved to :core-android-online-model (same package), with TitleDedupe and ReleaseTags.

// region UI models (app-owned; screens never touch extension objects directly)

enum class OnlineKind { MOVIE, SERIES, ANIME, LIVE, OTHER }

data class OnlineItem(
    val name: String,
    val url: String,
    val api: String,
    val posterUrl: String?,
    val posterHeaders: Map<String, String> = emptyMap(),
    val type: String? = null,
    val quality: String? = null,
    val score: Double? = null,
    /** Anime dub / sub status names from the extension ("Dubbed", "Subbed"). */
    val dub: Set<String> = emptySet(),
    /** R28 item 42: release year and episode count when the extension gives them with the result (search filters). */
    val year: Int? = null,
    val episodes: Int? = null,
) {
    val key: String get() = "$api|$url"
    /** Poster tags (language, release source, resolution, kind) — see [ReleaseTags]. */
    val tags: List<ReleaseTags.Tag> by lazy(LazyThreadSafetyMode.PUBLICATION) { ReleaseTags.parse(name, quality, type, dub) }
    /**
     * DEDUP-1: the title's identity across extensions, worked out once per card (the feed re-checks on each update).
     * Restructure P2-24c: public (was internal); :app's feeds read it through TitleDedupe.key.
     */
    val titleKey: TitleDedupe.Key by lazy(LazyThreadSafetyMode.PUBLICATION) { TitleDedupe.compute(name, type) }
}

data class OnlineRow(
    val api: String,
    val title: String,
    val items: List<OnlineItem>,
    val horizontal: Boolean = false,
    /** The provider's main-page request this row came from, for "See all" paging. */
    val pageName: String? = null,
    val pageData: String? = null,
    val hasNext: Boolean = false,
)

data class OnlinePage(val items: List<OnlineItem>, val hasNext: Boolean)

data class OnlineEpisode(
    val data: String,
    val name: String?,
    val season: Int?,
    val episode: Int?,
    val posterUrl: String?,
    val description: String?,
    val runtimeMin: Int?,
    /** R28-47: air date (epoch ms) and the episode's own score out of 10, when the extension sends them. */
    val date: Long? = null,
    val score: Double? = null,
) {
    val label: String get() = buildString {
        if (episode != null) append("E").append(episode)
        val n = name?.takeIf { it.isNotBlank() }
        if (n != null) { if (isNotEmpty()) append(" · "); append(n) }
        if (isEmpty()) append("Episode")
    }
}

data class OnlineSeason(val number: Int?, val title: String)

data class OnlineDetail(
    val api: String,
    val url: String,
    val name: String,
    val kind: OnlineKind,
    val type: String,
    val posterUrl: String?,
    val backgroundUrl: String?,
    val posterHeaders: Map<String, String>,
    val plot: String?,
    val year: Int?,
    val tags: List<String>,
    val durationMin: Int?,
    val score: Double?,
    val contentRating: String?,
    /** Movie / live stream data for loadLinks. */
    val playData: String?,
    /** Episodes per audio version ("Sub", "Dub", "" when the source has no versions). */
    val episodes: Map<String, List<OnlineEpisode>>,
    val seasonNames: Map<Int, String>,
    val recommendations: List<OnlineItem>,
    /** Ids on tracking/metadata sites (when the extension provides them). */
    val malId: Int? = null,
    val aniListId: Int? = null,
    val imdbId: String? = null,
    val tmdbId: Int? = null,
    val unsupportedReason: String? = null,
    /** META-1: cast and trailer addresses the extension gave (CloudStream `actors` / `trailers`). */
    val cast: List<OnlineCast> = emptyList(),
    val trailers: List<String> = emptyList(),
    /** R28-47: everything else a CloudStream answer carries, so the page can show all of it. */
    val status: String? = null,
    val nextAiring: OnlineNextAiring? = null,
    val comingSoon: Boolean = false,
    val altTitles: List<String> = emptyList(),
    val logoUrl: String? = null,
    val syncIds: Map<String, String> = emptyMap(),
) {
    val versions: List<String> get() = episodes.keys.toList()
    fun seasons(version: String): List<OnlineSeason> =
        episodes[version].orEmpty().map { it.season }.distinct().sortedBy { it ?: Int.MAX_VALUE }.map { s ->
            OnlineSeason(s, s?.let { seasonNames[it] ?: "Season $it" } ?: "Episodes")
        }
}

/** META-1: one cast member: name, character (or role) and photo when the extension has them. */
data class OnlineCast(val name: String, val role: String? = null, val image: String? = null, val voiceActor: String? = null, val voiceImage: String? = null)

/** R28-47: the next episode the source knows of (CloudStream `nextAiring`). [unixTime] is in seconds. */
data class OnlineNextAiring(val episode: Int, val season: Int?, val unixTime: Long)

data class OnlineLink(
    val name: String,
    val source: String,
    val url: String,
    val referer: String?,
    val quality: Int,
    val isHls: Boolean,
    val isDash: Boolean,
    val headers: Map<String, String>,
    /** The extension's own link object (needed for its video interceptor). Not compared. */
    val raw: ExtractorLink? = null,
    /** Separate audio files that play together with this video (url → headers). */
    val audioTracks: List<Pair<String, Map<String, String>>> = emptyList(),
    /** B17: the other extension this link came from (null = the title's own extension). Not compared. */
    val via: String? = null,
    /**
     * r50 item 11 (owner: "in source, sub and dub show the same source"): true when the link's audio is not tied to
     * the Sub / Dub version that is playing (stream add-ons, another extension's title with one unnamed version).
     * Such a link is labelled only by what its own name says, never by the version. Not compared.
     */
    val audioUnknown: Boolean = false,
    /**
     * Q1 (r52): a DRM link the player can open with standard Media3 DRM, as CloudStream does: Widevine through the
     * link's own license server, or ClearKey with the key the source itself supplies. Null = a clear stream. Not compared.
     */
    val drm: OnlineDrm? = null,
) {
    /** r50 item 11: the version a link's audio is judged by: [version], or "" when the link isn't tied to it. */
    fun audioVersion(version: String): String = if (audioUnknown) "" else version
    /** What the link says about itself (name + source), the text its audio is read from. */
    val audioText: String get() = "$name $source"
    override fun equals(other: Any?): Boolean = other is OnlineLink && other.url == url && other.name == name && other.source == source &&
        other.referer == referer && other.quality == quality && other.isHls == isHls && other.isDash == isDash && other.headers == headers
    override fun hashCode(): Int = listOf(name, source, url, referer, quality, isHls, isDash, headers).hashCode()
    val qualityLabel: String get() = when (quality) {
        0 -> "Auto"; 400, -1 -> ""; 2160 -> "4K"; in 1..4320 -> "${quality}p"; else -> ""
    }
    val formatLabel: String get() = when { isHls -> "HLS"; isDash -> "DASH"; audioOnly -> "Audio only"; else -> container?.uppercase() ?: "Direct" }
    /** File extension of the link's path, lowercase ("mp4", "mp3", "m3u8"…). */
    val container: String? get() = url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase().takeIf { it.length in 2..5 }
    /** Plain audio files (no picture). Never preferred over a video. */
    val audioOnly: Boolean get() = !isHls && !isDash && (container in AUDIO_EXT || AUDIO_NAME_RX.containsMatchIn(name))
    /** Comparable quality: "unknown" ranks like a typical 720p source. P2-24c: public (was internal); :app sorts by it. */
    val rank: Int get() = when { quality in 1..4320 && quality != 400 -> quality; else -> 720 }
}

// R15: was compiled on every `audioOnly` read (sorting, filters and list items called it per link).
private val AUDIO_NAME_RX = Regex("""\((mp3|m4a|aac|flac|ogg|opus|wav|vbr mp3)\)""", RegexOption.IGNORE_CASE)
private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "oga", "opus", "wav", "wma", "ogg")

data class OnlineSubtitle(
    val language: String, val url: String, val headers: Map<String, String>,
    /** B20 S6: made by Yumeiro (a translation); turned on when added and never offered as "more from the source". */
    val auto: Boolean = false,
)

/**
 * Q1 (r52): why a source was not offered. The player used to call every one of these "protected"; most are not.
 * [DRM] is only a DRM scheme Android can't open here (PlayReady, or Widevine / ClearKey without a license server or key).
 */
enum class SkipKind { DRM, TORRENT, UNSUPPORTED, FAILED, TIMEOUT }

/** Q1 (r52): standard DRM data from a CloudStream DrmExtractorLink. [clearKeys] are "kid:key" hex pairs. */
data class OnlineDrm(
    val scheme: dev.asfakul.yumeiro.stream.DrmScheme,
    val licenseUrl: String? = null,
    val clearKeys: String? = null,
    val keyRequestParameters: Map<String, String> = emptyMap(),
)

/** Events while resolving links for one title / episode. */
sealed interface LinkEvent {
    data class Link(val link: OnlineLink) : LinkEvent
    data class Subtitle(val subtitle: OnlineSubtitle) : LinkEvent
    /** [url]: set for torrents, which the player skips but a forced download can fetch through TorrServer. */
    data class Skipped(val reason: String, val url: String? = null, val kind: SkipKind = SkipKind.FAILED) : LinkEvent
    data class Done(val ok: Boolean, val error: String? = null) : LinkEvent
}

// endregion
