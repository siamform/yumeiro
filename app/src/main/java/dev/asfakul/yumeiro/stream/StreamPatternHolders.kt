/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `stream` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object StreamPatternHolders : PatternHolders {
    override val owner = "stream"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.stream.TeraBoxApi", // B-29 jsToken pattern
        "dev.asfakul.yumeiro.stream.DiskWalaApi", // B-30 share id pattern
        "dev.asfakul.yumeiro.stream.SignedUrl", // r62 item 3 signed-link end times
        "dev.asfakul.yumeiro.stream.EpgGuide",
        "dev.asfakul.yumeiro.stream.AdFilterDataSource",
        "dev.asfakul.yumeiro.stream.HlsAdFilter",
        "dev.asfakul.yumeiro.stream.IncomingMediaKt",
        "dev.asfakul.yumeiro.stream.KvsPlayer",
        "dev.asfakul.yumeiro.stream.LinkHostsKt",
        "dev.asfakul.yumeiro.stream.LinkHosts", // T-1 info-hash patterns
        "dev.asfakul.yumeiro.stream.torrent.TorrentPlan", // B-31 info-hash, episode in file names
        "dev.asfakul.yumeiro.stream.LiveCountry", // Live TV country filter
        "dev.asfakul.yumeiro.stream.LiveFindKt", // LIVE-1 Live TV channel and country search
        "dev.asfakul.yumeiro.stream.M3uParser",
        "dev.asfakul.yumeiro.stream.PlaylistMarketKt",
        "dev.asfakul.yumeiro.stream.PlaylistStoreKt",
        "dev.asfakul.yumeiro.stream.SubtitleSniffer",
        "dev.asfakul.yumeiro.stream.WebPageExtractor",
        "dev.asfakul.yumeiro.stream.WebPageExtractorKt",
    )
}
