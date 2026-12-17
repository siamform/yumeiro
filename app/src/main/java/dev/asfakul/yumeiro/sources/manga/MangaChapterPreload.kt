/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.manga

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * r53 item 28: chapters ahead of the one being read are downloaded in the background (Reader settings → Preload next
 * chapters, off or 5–10), so the next chapter opens at once and keeps working when the connection drops. Their page
 * lists stay in memory and their pages in the reader's disk copy ([MangaPageBytes], the same one a page on screen uses),
 * one chapter after another, nearest first. Saved (offline) chapters are already on the phone and are skipped.
 */
object MangaChapterPreload {
    private val lists = android.util.LruCache<String, List<MangaPageRef>>(48)

    /** The reader's disk-copy key for [page] of source [providerId]. */
    fun key(providerId: String, page: MangaPageRef): String = providerId + "|" + (page.imageUrl ?: page.url) + "|" + page.index

    /** [chapterUrl]'s pages: from memory when preloaded, else from the source (and kept). */
    suspend fun pages(provider: MangaProvider, chapterUrl: String): List<MangaPageRef> {
        val k = provider.id + "|" + chapterUrl
        lists.get(k)?.let { return it }
        return provider.pages(chapterUrl).also { if (it.isNotEmpty()) lists.put(k, it) }
    }

    /** True when [chapterUrl]'s page list is in memory (for tests and the reader). */
    fun hasList(providerId: String, chapterUrl: String): Boolean = lists.get("$providerId|$chapterUrl") != null

    /** Downloads [chapters] (page lists, then every page) one after another; a failing chapter is skipped. */
    suspend fun run(context: Context, provider: MangaProvider, chapters: List<MangaChapter>) {
        if (provider.ecosystem == "offline") return
        val bytes = MangaPageBytes.of(context)
        for (ch in chapters) {
            coroutineContext.ensureActive()
            try {
                for (p in pages(provider, ch.url)) {
                    coroutineContext.ensureActive()
                    bytes.get(key(provider.id, p)) { provider.image(p).bytes }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { continue }
        }
    }
}
