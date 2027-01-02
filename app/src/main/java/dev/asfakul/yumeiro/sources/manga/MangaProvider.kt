/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.manga

/**
 * Reading source used by the manga reader. Mihon extensions and JavaScript sources implement it;
 * the UI never knows which one it is talking to.
 */
interface MangaProvider {
    /** Stable id, unique across ecosystems. */
    val id: String
    val name: String
    val lang: String
    val ecosystem: String
    val nsfw: Boolean
    val supportsLatest: Boolean
    val baseUrl: String?

    suspend fun popular(page: Int): MangaListPage
    suspend fun latest(page: Int): MangaListPage
    suspend fun search(query: String, page: Int): MangaListPage
    suspend fun details(url: String): MangaDetails
    suspend fun chapters(url: String): List<MangaChapter>
    suspend fun pages(chapterUrl: String): List<MangaPageRef>
    /** Downloads one page image (with the headers and cookies the source needs). */
    suspend fun image(page: MangaPageRef): MangaImage
    /** Headers cover images need (many sources check Referer / User-Agent). */
    fun coverHeaders(): Map<String, String> = emptyMap()
    /** r44 (owner): the title's page on the source's own website, for "Open in browser"; null when there is none. */
    fun webUrl(url: String): String? = MangaWeb.join(baseUrl, url)
    /** r48 item 26: a chapter's own page on the source's website (its comments live there); null when none. */
    fun chapterWebUrl(chapterUrl: String): String? = webUrl(chapterUrl)

    /**
     * r44 (message 17, manga 2a): the source's own search filters (a fresh copy holding the ones in use), or null
     * when it has none. [useFilters] sets the ones [search] sends (null = the source's defaults).
     */
    fun sourceFilters(): eu.kanade.tachiyomi.source.model.FilterList? = null
    fun useFilters(filters: eu.kanade.tachiyomi.source.model.FilterList?) {}
    /** How many of the source's filters are changed from its defaults (0 = none in use). */
    fun filtersInUse(): Int = 0

    /**
     * r44 (message 17, manga 2b): the source's own settings (Mihon ConfigurableSource): the preferences file they
     * are kept in, or null when the source has no settings; [setupSettings] fills the screen with them.
     */
    fun settingsKey(): String? = null
    fun setupSettings(screen: androidx.preference.PreferenceScreen) {}
}
