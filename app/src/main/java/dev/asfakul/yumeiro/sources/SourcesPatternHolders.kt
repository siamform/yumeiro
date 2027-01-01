/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `sources` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object SourcesPatternHolders : PatternHolders {
    override val owner = "sources"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.sources.ecosystem.MiruTimeAdapter", // r65 #109-6 MiruTime patterns
        "dev.asfakul.yumeiro.sources.ecosystem.MiruHostKt", // r65 #109-6 MiruTime patterns
        "dev.asfakul.yumeiro.sources.ecosystem.MiruHost", // r65 #109-6 MiruTime patterns
        "dev.asfakul.yumeiro.sources.ecosystem.MiruIndexKt", // r65 #109-6 MiruTime patterns
        "dev.asfakul.yumeiro.sources.ecosystem.MiruTextKt", // r65 #109-6 MiruTime patterns
        "dev.asfakul.yumeiro.sources.ecosystem.MiruHtmlKt", // r65 #109-6 MiruTime patterns
        "dev.asfakul.yumeiro.sources.ecosystem.MiruMapKt", // r65 #109-6 MiruTime patterns
        "dev.asfakul.yumeiro.sources.ecosystem.MiruCrypto", // r65 #109-6 MiruTime patterns
        "dev.asfakul.yumeiro.sources.novel.LegadoRules", // R28 item 39 Legado rules
        "dev.asfakul.yumeiro.sources.novel.NovelBackends", // R28 item 39 novel text check
        "dev.asfakul.yumeiro.sources.ecosystem.SoraAdapter", // R28 item 39 Sora module scripts
        "dev.asfakul.yumeiro.sources.ecosystem.HikariRepoParser", // r28 item 19 Hikari repo
        "dev.asfakul.yumeiro.sources.ecosystem.ZangetsuAdapter", // r28 item 19 Zangetsu details
        "dev.asfakul.yumeiro.sources.hub.HubDiscover",
        "dev.asfakul.yumeiro.sources.novel.NovelSiteCheck",
        "dev.asfakul.yumeiro.sources.manga.MangaChapterOrder",
        "dev.asfakul.yumeiro.sources.novel.NovelText",
        "dev.asfakul.yumeiro.sources.novel.NovelSources",
        "dev.asfakul.yumeiro.sources.novel.NovelSpeech",
        "dev.asfakul.yumeiro.sources.ecosystem.SeanimeParser", // Seanime plugin manifests
        "dev.asfakul.yumeiro.sources.ecosystem.SeanimeAdapter", // Seanime imports, chapter numbers
        "dev.asfakul.yumeiro.sources.UniversalAdd",
        "dev.asfakul.yumeiro.sources.UniversalAddKt",
        "dev.asfakul.yumeiro.sources.drama.DramaHealth",
        "dev.asfakul.yumeiro.sources.drama.DramaHealthKt",
        "dev.asfakul.yumeiro.sources.drama.OnShortCatalogKt",
        "dev.asfakul.yumeiro.sources.drama.YumeiroDrama",
        "dev.asfakul.yumeiro.sources.classics.YumeiroClassicsProvider", // OWN-9 adult words, ids, query cleaning
        "dev.asfakul.yumeiro.sources.anime.YumeiroAnimeProvider", // ANIME-1 series / adult / title filters
        "dev.asfakul.yumeiro.sources.wwe.WweRules", // 22-Dec item 39 shelves / ids
        "dev.asfakul.yumeiro.sources.anime.AnimeRx", // ANIME-1 id / series / adult / title patterns
        "dev.asfakul.yumeiro.sources.manga.MangaTlPlan", // F-11 bubble filter (first touch is the reader)
        "dev.asfakul.yumeiro.sources.js.JsBridgeKt",
        "dev.asfakul.yumeiro.sources.js.JsProvidersKt",
        "dev.asfakul.yumeiro.sources.js.JsUnpacker",
        "dev.asfakul.yumeiro.sources.servers.TreeProviderKt",
        "dev.asfakul.yumeiro.sources.stremio.StremioProviderKt",
        "dev.asfakul.yumeiro.sources.tachiyomi.AniyomiProviderKt",
        "dev.asfakul.yumeiro.sources.tachiyomi.TachiyomiExtensionsKt",
        "dev.asfakul.yumeiro.sources.websites.SiteCardsKt", // r54 item 33 website sources
        "dev.asfakul.yumeiro.sources.websites.SiteDetailKt", // r54 item 33 website sources
        "dev.asfakul.yumeiro.sources.websites.SiteLinksKt", // r54 item 33 website sources
        "dev.asfakul.yumeiro.sources.websites.SiteDooPlayKt", // r59 item 33b DooPlay sites
        "dev.asfakul.yumeiro.sources.websites.SiteValidatorKt", // r62 item 2A website validator
        "dev.asfakul.yumeiro.sources.websites.SiteProbeKt", // r54 item 33 website sources
        "dev.asfakul.yumeiro.sources.websites.SitePagesKt", // r55 item 33 website sources (manga / novel pages)
        "dev.asfakul.yumeiro.sources.websites.SitePagingKt", // r55 item 33 website sources (next-page links)
        "dev.asfakul.yumeiro.sources.websites.SiteTraitsKt", // r55 item 33 website sources (content type, DRM)
    )
}
