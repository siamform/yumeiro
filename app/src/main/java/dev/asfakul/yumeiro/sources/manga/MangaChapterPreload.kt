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
 * Only preloaded lists are kept, and the reader takes one from memory for [FRESH_MS] only (a source's page links can
 * expire); after that it asks the source again and falls back to the kept list when the source fails.
 */
object MangaChapterPreload {
    private class Kept(val pages: List<MangaPageRef>, val at: Long)

    private val lists = android.util.LruCache<String, Kept>(48)
    const val FRESH_MS = 30 * 60_000L

    /** The reader's disk-copy key for [page] of source [providerId]. */
    fun key(providerId: String, page: MangaPageRef): String = providerId + "|" + (page.imageUrl ?: page.url) + "|" + page.index

    private fun fresh(k: String, now: Long): List<MangaPageRef>? = lists.get(k)?.takeIf { now - it.at < FRESH_MS }?.pages

    /** [chapterUrl]'s pages: a fresh preloaded list, else the source's (else a kept list when the source fails). */
    suspend fun pages(provider: MangaProvider, chapterUrl: String, now: Long = System.currentTimeMillis()): List<MangaPageRef> {
        val k = provider.id + "|" + chapterUrl
        fresh(k, now)?.let { return it }
        val kept = lists.get(k)?.pages
        return if (kept == null) provider.pages(chapterUrl)
        else runCatching { provider.pages(chapterUrl) }.getOrElse { if (it is CancellationException) throw it else kept }
    }

    /** True when [chapterUrl]'s page list was preloaded (for tests and the reader). */
    fun hasList(providerId: String, chapterUrl: String): Boolean = lists.get("$providerId|$chapterUrl") != null

    /** Keeps [pages] as [chapterUrl]'s preloaded list (taken at [now]). */
    fun keep(providerId: String, chapterUrl: String, pages: List<MangaPageRef>, now: Long = System.currentTimeMillis()) {
        if (pages.isNotEmpty()) lists.put("$providerId|$chapterUrl", Kept(pages, now))
    }

    /**
     * r62 item 28: what preloading is doing, for the reader's settings (progress and a Stop button). [stopped] is set
     * when the person stopped it, or a rule did (mobile data with Wi-Fi only on, the data limit reached).
     */
    data class Status(val done: Int, val total: Int, val bytes: Long, val running: Boolean, val stopped: Reason? = null)
    enum class Reason { CANCELLED, METERED, LIMIT }

    private val _status = kotlinx.coroutines.flow.MutableStateFlow<Status?>(null)
    val status: kotlinx.coroutines.flow.StateFlow<Status?> = _status
    @Volatile private var cancelGen = 0

    /** Stops the preloading that is running (the reader starts it again for the next chapter only if asked). */
    fun cancel() { cancelGen++ }

    /** r62 item 28: true while the phone's connection is metered (mobile data, a metered hotspot). */
    fun metered(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching false
        !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    /**
     * Downloads [chapters] (page lists, then every page) one after another; a failing chapter is skipped.
     * r62 item 28: stops at [limitBytes] downloaded (kept below the disk copy's own cap, so preloading never pushes
     * the chapter being read out of it), when [allowed] says no (Wi-Fi only on mobile data), or on [cancel].
     * Pages already on disk cost nothing and are not counted.
     */
    suspend fun run(
        context: Context, provider: MangaProvider, chapters: List<MangaChapter>,
        limitBytes: Long = Long.MAX_VALUE, allowed: () -> Boolean = { true },
    ) {
        if (provider.ecosystem == "offline" || chapters.isEmpty()) return
        val bytes = MangaPageBytes.of(context)
        val gen = cancelGen
        var used = 0L
        fun stop(r: Reason, done: Int) { _status.value = Status(done, chapters.size, used, false, r) }
        _status.value = Status(0, chapters.size, 0, true)
        for ((i, ch) in chapters.withIndex()) {
            coroutineContext.ensureActive()
            if (gen != cancelGen) return stop(Reason.CANCELLED, i)
            if (!allowed()) return stop(Reason.METERED, i)
            try {
                val list = fresh(provider.id + "|" + ch.url, System.currentTimeMillis()) ?: provider.pages(ch.url).also { keep(provider.id, ch.url, it) }
                for (p in list) {
                    coroutineContext.ensureActive()
                    if (gen != cancelGen) return stop(Reason.CANCELLED, i)
                    if (used >= limitBytes) return stop(Reason.LIMIT, i)
                    var fetched = 0
                    bytes.get(key(provider.id, p)) { provider.image(p).bytes.also { fetched = it.size } }
                    used += fetched
                }
            } catch (e: CancellationException) { _status.value = _status.value?.copy(running = false); throw e } catch (_: Exception) { continue }
            _status.value = Status(i + 1, chapters.size, used, true)
        }
        _status.value = Status(chapters.size, chapters.size, used, false)
    }
}
