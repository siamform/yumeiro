/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.youtube.music

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * r48 item 15: YouTube Music songs you stream are kept in a size-capped cache (least recently played goes first), so
 * a song heard once plays again with no connection and shows under "Cached" on YouTube Music's home. Downloads stay
 * separate (they are never evicted); this cache lives in the app's cache folder, so Android may clear it too.
 */
@OptIn(UnstableApi::class)
object SongCache {
    const val MAX_BYTES = 512L * 1024 * 1024
    private const val KEY_PREFIX = "ym:"

    @Volatile private var cache: SimpleCache? = null
    private val _changed = MutableStateFlow(0)
    /** Bumps when a song finishes caching or the cache is cleared, so lists can re-read [cachedIds]. */
    val changed: StateFlow<Int> = _changed.asStateFlow()

    fun keyFor(videoId: String) = KEY_PREFIX + videoId
    fun idOf(key: String): String? = key.takeIf { it.startsWith(KEY_PREFIX) }?.removePrefix(KEY_PREFIX)?.takeIf { it.isNotBlank() }

    fun get(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.applicationContext.cacheDir, "ym_song_cache"),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context.applicationContext),
        ).also { cache = it }
    }

    /** A cache-reading source for `mtyt://` songs whose misses go to [upstream] (which resolves the stream). */
    fun dataSource(context: Context, upstream: DataSource): DataSource = CacheDataSource(
        get(context), upstream, androidx.media3.datasource.FileDataSource(),
        androidx.media3.datasource.cache.CacheDataSink(get(context), SINK_FRAGMENT_BYTES),
        CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR,
        null,
        { spec -> dev.asfakul.yumeiro.youtube.YouTubeAudioDataSource.videoIdOf(spec.uri)?.let(::keyFor) ?: spec.key ?: spec.uri.toString() },
    )

    private const val SINK_FRAGMENT_BYTES = 5L * 1024 * 1024

    /** True when the whole song [videoId] is in the cache (so it plays offline). */
    fun isComplete(context: Context, videoId: String): Boolean = complete(get(context), keyFor(videoId))

    private fun complete(c: SimpleCache, key: String): Boolean {
        val len = ContentMetadata.getContentLength(c.getContentMetadata(key))
        return len > 0 && c.getCachedBytes(key, 0, len) >= len
    }

    /** Ids of the songs cached in full. Disk work: call off the main thread. */
    fun cachedIds(context: Context): Set<String> {
        val c = get(context)
        return c.keys.mapNotNull { k -> idOf(k)?.takeIf { complete(c, k) } }.toSet()
    }

    /** Bytes the cache holds now. */
    fun sizeBytes(context: Context): Long = get(context).cacheSpace

    fun clear(context: Context) {
        val c = get(context)
        c.keys.toList().forEach { runCatching { c.removeResource(it) } }
        notifyChanged()
    }

    fun notifyChanged() { _changed.value = _changed.value + 1 }
}
