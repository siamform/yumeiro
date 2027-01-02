/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui

import dev.asfakul.yumeiro.text.PatternHolders

/**
 * Restructure P2-3: the classes of the `ui` package whose static initialiser compiles patterns, warmed off the main
 * thread by [dev.asfakul.yumeiro.text.RegexWarmup]. RegexGuardTest keeps the app-wide set complete, and each name needs
 * a `-keepnames` line in app/proguard-pattern-holders.pro (BUG-008, PatternHoldersTest checks both).
 */
internal object UiPatternHolders : PatternHolders {
    override val owner = "ui"

    override val classNames = listOf(
        "dev.asfakul.yumeiro.ui.screens.video.PlayerScreenshot", // r55 item 21 screenshot file names
        "dev.asfakul.yumeiro.ui.screens.library.LibrarySearch", // r53 item 22 library search words
        "dev.asfakul.yumeiro.ui.screens.library.LocalTitlesUiKt", // r48 #91 poster file names
        "dev.asfakul.yumeiro.ui.image.YtThumbs", // r37 item 11 full-resolution YouTube thumbnails
        "dev.asfakul.yumeiro.ui.screens.stream.StreamLaunch",
        "dev.asfakul.yumeiro.ui.components.ErrorHelp",
        "dev.asfakul.yumeiro.ui.components.SearchSuggestKt",
        "dev.asfakul.yumeiro.ui.screens.home.HomeOnlineKt",
        "dev.asfakul.yumeiro.ui.screens.music.MusicMixKt",
        "dev.asfakul.yumeiro.ui.screens.music.MusicScreenKt",
        "dev.asfakul.yumeiro.ui.screens.online.OnlineHomeHeroKt",
        "dev.asfakul.yumeiro.ui.screens.online.YumixFeed",
        "dev.asfakul.yumeiro.ui.screens.online.YumixFeed\$Category",
        "dev.asfakul.yumeiro.ui.screens.online.YumixFilterKt",
        "dev.asfakul.yumeiro.ui.screens.settings.SettingsCatalogKt",
        "dev.asfakul.yumeiro.ui.screens.stream.StreamPlaylistUiKt",
        "dev.asfakul.yumeiro.ui.screens.stream.StreamScreenKt",
        "dev.asfakul.yumeiro.ui.screens.watch.StreamWatch",
        "dev.asfakul.yumeiro.ui.screens.watch.StreamWatchPanelKt",
        "dev.asfakul.yumeiro.ui.screens.watch.WatchKind",
    )
}
