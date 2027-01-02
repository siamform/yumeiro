/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `online` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object OnlinePatternHolders : PatternHolders {
    override val owner = "online"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.online.OnlineErrors", // 22-Dec item 76 A looksTechnical
        "dev.asfakul.yumeiro.online.SourceDetails", // 22-Dec item 34 source facts
        "dev.asfakul.yumeiro.online.OpenFlow", // r71 title match
        "dev.asfakul.yumeiro.online.telegram.td.TgBotSearch", // r67 bot search patterns
        "dev.asfakul.yumeiro.online.meta.TrackerRatings", // r69 tracker rating patterns
        "dev.asfakul.yumeiro.online.OnlineSettings", // r63 item 7 per-profile tracker sign-in names
        "dev.asfakul.yumeiro.online.web.CaptchaTokens", // r56 item 30 solveCaptcha site keys, WebView version
        "dev.asfakul.yumeiro.online.DrmLinks", // r52 Q1 DRM / torrent link kinds
        "dev.asfakul.yumeiro.online.download.CloudSave", // r53 item 27 season / episode for cloud names
        "dev.asfakul.yumeiro.online.telegram.TgTitle", // r42 Telegram title guess
        "dev.asfakul.yumeiro.online.telegram.td.TgShelf\$Episode", // r31 Telegram shelf episode names
        "dev.asfakul.yumeiro.online.telegram.td.TgShelf\$Match", // r31 Telegram shelf matching
        "dev.asfakul.yumeiro.online.telegram.td.TgHomeFeed", // r36 N4 Telegram home banner titles
        "dev.asfakul.yumeiro.online.anime.SkipMatchKt", // r41 item 54 AniSkip season / title matching
        "dev.asfakul.yumeiro.online.subtitles.FreeSubtitlesKt", // R28 item 51 keyless subtitle sites
        "dev.asfakul.yumeiro.online.upcoming.UpcomingQuery", // R28 item 48 Upcoming filter
        "dev.asfakul.yumeiro.online.upcoming.UpcomingSources", // R28 item 48 Upcoming sources
        "dev.asfakul.yumeiro.online.web.BrowseShieldKt", // R28 item 45 browser ad shield
        "dev.asfakul.yumeiro.online.ServerMemory", // r28 item 26 server names
        "dev.asfakul.yumeiro.online.reddit.RedditWeb", // r28 item 23 / r31 §12 subreddit names
        "dev.asfakul.yumeiro.online.vault.VaultHtml", // F1 Vault data block
        "dev.asfakul.yumeiro.online.vault.VaultLinks", // F1 Vault link rules
        "dev.asfakul.yumeiro.online.TitleDedupe",
        "dev.asfakul.yumeiro.online.OtherSources",
        "dev.asfakul.yumeiro.online.web.WebDownloads\$Holder",
        "dev.asfakul.yumeiro.online.AudioLanguages",
        "dev.asfakul.yumeiro.online.meta.TitleFacts",
        "dev.asfakul.yumeiro.online.EpisodeMatcherKt",
        "dev.asfakul.yumeiro.online.ExtensionFormats",
        "dev.asfakul.yumeiro.online.ExtensionManagerKt",
        "dev.asfakul.yumeiro.online.ExtensionMarketKt",
        "dev.asfakul.yumeiro.online.ExtensionModelsKt",
        "dev.asfakul.yumeiro.online.ShortDramaWords", // P2-24d: short-drama words (were in sources.drama.YumeiroDrama)
        "dev.asfakul.yumeiro.online.ExtensionScanner",
        "dev.asfakul.yumeiro.online.ExtensionScannerKt",
        "dev.asfakul.yumeiro.online.OnlinePlaybackKt",
        "dev.asfakul.yumeiro.online.OnlineSessionKt",
        "dev.asfakul.yumeiro.online.OnlineRepositoryKt",
        "dev.asfakul.yumeiro.online.OnlineModelsKt", // P2-24a: OnlineLink.audioOnly name pattern (split from OnlineRepositoryKt)
        "dev.asfakul.yumeiro.online.ReleaseTags",
        "dev.asfakul.yumeiro.online.SearchRankerKt",
        "dev.asfakul.yumeiro.online.SourceFacts",
        "dev.asfakul.yumeiro.online.UrlFixKt",
        "dev.asfakul.yumeiro.online.anime.AnimeIdsKt",
        "dev.asfakul.yumeiro.online.download.DownloadNaming",
        "dev.asfakul.yumeiro.online.download.DownloadNamingKt",
        "dev.asfakul.yumeiro.online.download.ExternalDownloaderKt",
        "dev.asfakul.yumeiro.online.download.HlsDownloaderKt",
        "dev.asfakul.yumeiro.online.download.OnlineDownloads",
        "dev.asfakul.yumeiro.online.subtitles.SubDLKt",
        "dev.asfakul.yumeiro.online.subtitles.SubSourceKt",
        "dev.asfakul.yumeiro.online.subtitles.SubtitleArchiveKt",
        "dev.asfakul.yumeiro.online.subtitles.SubtitleHubKt",
        "dev.asfakul.yumeiro.online.web.AdFilter",
        "dev.asfakul.yumeiro.online.meta.TrailerLanguage", // r70 item 43 trailer title words
        "dev.asfakul.yumeiro.online.ExtensionPopups", // ADR-014 classifier words (first touch is a window check on main)
        "dev.asfakul.yumeiro.online.ExtensionCheckWindows", // ADR-059 check-window words (first touch is a window check on main)
        "dev.asfakul.yumeiro.online.telegram.TelegramPublicKt", // F-02 public post / channel name
        "dev.asfakul.yumeiro.online.web.SiteMetaKt", // WEB-ADD-1 site name and icon from the page
    )
}
