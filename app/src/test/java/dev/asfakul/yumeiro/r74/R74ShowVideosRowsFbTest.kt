/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r74

import dev.asfakul.yumeiro.online.ExtensionManager.LoadInfo
import dev.asfakul.yumeiro.ui.screens.online.YumixFeed
import dev.asfakul.yumeiro.ui.screens.online.filterExtensionNames
import org.junit.Assert.assertTrue
import org.junit.Test

/** Item 78 fail-before (old code): these must FAIL here; the pass-after is R74ShowVideosRowsTest. */
class R74ShowVideosRowsFbTest {
    @Test fun fb_loadedExtensionWithNoProviderHasARow() {
        val list = listOf(Triple("M3UPlaylistPlayerProvider", LoadInfo(emptyList(), loaded = true), listOf("Live")))
        val rows = YumixFeed.pendingExtensions(true, list, setOf("Netflix"), hideAdult = true)
        assertTrue("item 78: loaded with no provider has no row in Show videos from: $rows", "M3UPlaylistPlayerProvider" in rows)
    }

    @Test fun fb_searchCncVerseFindsItsProviders() {
        val hits = filterExtensionNames(listOf("Netflix", "Prime Video", "Hotstar"), "cnc verse")
        assertTrue("item 78: searching the extension's own name finds none of its providers: $hits", hits.isNotEmpty())
    }
}
