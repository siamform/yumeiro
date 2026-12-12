/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.youtube.music

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * r48 item 25: "Download playlist" saved every song but forgot the playlist, so a downloaded playlist
 * could only be found again song by song in the flat Downloaded shelf. The playlist (title, cover and its
 * songs in order) is now kept when its download is confirmed, per profile; the YouTube Music home lists
 * those that have songs on the device and plays them offline in the playlist's order.
 */
object DownloadedPlaylists {
    data class Entry(val browseId: String, val title: String, val thumbnail: String?, val ids: List<String>, val at: Long)

    const val MAX = 100
    private const val KEY = "list"
    private val _all = MutableStateFlow<List<Entry>>(emptyList())
    val all: StateFlow<List<Entry>> = _all.asStateFlow()
    @Volatile private var loadedFor: String? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(
        dev.asfakul.yumeiro.profiles.Profiles.prefsName(c, "ym_downloaded_playlists"), Context.MODE_PRIVATE)

    fun load(c: Context) {
        val name = dev.asfakul.yumeiro.profiles.Profiles.prefsName(c, "ym_downloaded_playlists")
        if (loadedFor == name) return
        _all.value = decode(prefs(c).getString(KEY, null))
        loadedFor = name
    }

    /** Remembers (or refreshes) [browseId]; newest first, at most [MAX]. */
    fun remember(c: Context, browseId: String, title: String, thumbnail: String?, ids: List<String>) {
        load(c)
        if (browseId.isBlank() || ids.isEmpty()) return
        val next = upsert(_all.value, Entry(browseId, title, thumbnail, ids.distinct(), System.currentTimeMillis()))
        _all.value = next
        prefs(c).edit().putString(KEY, encode(next)).apply()
    }

    fun forget(c: Context, browseId: String) {
        load(c)
        val next = _all.value.filterNot { it.browseId == browseId }
        _all.value = next
        prefs(c).edit().putString(KEY, encode(next)).apply()
    }

    /** Pure: [e] replaces the entry with its id and goes first. */
    fun upsert(list: List<Entry>, e: Entry): List<Entry> = (listOf(e) + list.filterNot { it.browseId == e.browseId }).take(MAX)

    /** Pure: the playlist's songs that are on the device, in the playlist's order. */
    fun <T> onDevice(e: Entry, saved: Map<String, T>): List<T> = e.ids.mapNotNull { saved[it] }

    fun encode(list: List<Entry>): String = JSONArray().also { a ->
        list.forEach { e ->
            a.put(JSONObject().put("b", e.browseId).put("t", e.title).put("th", e.thumbnail ?: "").put("at", e.at)
                .put("ids", JSONArray().also { ids -> e.ids.forEach { ids.put(it) } }))
        }
    }.toString()

    fun decode(s: String?): List<Entry> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val ids = o.optJSONArray("ids") ?: return@mapNotNull null
            Entry(o.optString("b"), o.optString("t"), o.optString("th").ifBlank { null },
                (0 until ids.length()).map { ids.optString(it) }.filter { it.isNotBlank() }, o.optLong("at"))
                .takeIf { it.browseId.isNotBlank() && it.ids.isNotEmpty() }
        }
    }.getOrDefault(emptyList())
}
