/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.ui.screens.youtube.ymCachedSongs
import dev.asfakul.yumeiro.youtube.YtItem
import dev.asfakul.yumeiro.youtube.music.SongCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** r48 item 15: YouTube Music "Cached" shelf. */
class SongCacheShelfTest {
    private fun song(id: String, music: Boolean = true) = YtItem(id = id, url = "u", title = id, channel = "c", music = music)

    @Test fun shelfListsCachedSongsNotDownloadsNewestFirst() {
        val history = listOf(song("a"), song("b"), song("v", music = false), song("c"), song("a"))
        assertEquals(listOf("a", "c"), ymCachedSongs(history, cached = setOf("a", "c", "v"), downloaded = setOf("b")).map { it.id })
        assertEquals(emptyList<String>(), ymCachedSongs(history, cached = setOf("b"), downloaded = setOf("b")).map { it.id })
    }

    @Test fun keysRoundTrip() {
        assertEquals("dQw4w9WgXcQ", SongCache.idOf(SongCache.keyFor("dQw4w9WgXcQ")))
        assertNull(SongCache.idOf("https://other/file.mp4"))
    }
}
