/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r50

import dev.asfakul.yumeiro.data.model.AudioTrack
import dev.asfakul.yumeiro.data.model.VideoItem
import dev.asfakul.yumeiro.data.music.FavoriteLook
import dev.asfakul.yumeiro.online.OnlineBookmarks
import dev.asfakul.yumeiro.ui.screens.library.LikedEntry
import dev.asfakul.yumeiro.ui.screens.library.libraryDownloadedPlaylists
import dev.asfakul.yumeiro.ui.screens.library.libraryTrackMap
import dev.asfakul.yumeiro.ui.screens.library.likedEntries
import dev.asfakul.yumeiro.youtube.music.DownloadedPlaylists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** r50 items 25 / 48: Library music — playlist songs from outside the library, liked items, downloaded playlists. */
class LibraryMusicTest {
    private fun t(id: String, fav: Boolean = false) = AudioTrack(id, "T$id", "A", "Al", 1000L, "u://$id", isFavorite = fav)

    @Test fun playlistSongsOutsideTheLibraryAreKept() {
        val saved = listOf(t("yt_1"), t("yt_2"), t("lib_1"))
        val got = FavoriteLook.inPlaylists(saved, playlistIds = setOf("yt_1", "lib_1"), libraryIds = setOf("lib_1"))
        assertEquals(listOf("yt_1"), got.map { it.id })
    }

    @Test fun inPlaylistsDoesNotMarkThemLiked() {
        val got = FavoriteLook.inPlaylists(listOf(t("yt_1", fav = true)), setOf("yt_1"), emptySet())
        assertFalse(got.single().isFavorite)
    }

    @Test fun keepPutsFreshFirstNoDuplicatesCapped() {
        val cur = listOf(t("a"), t("b"), t("c"))
        val got = FavoriteLook.keep(cur, listOf(t("b"), t("d")), max = 3)
        assertEquals(listOf("b", "d", "a"), got.map { it.id })
    }

    @Test fun trackMapPrefersLibraryThenLikedThenPlaylist() {
        val lib = listOf(t("x"))
        val liked = listOf(t("x").copy(title = "liked copy"), t("y"))
        val pl = listOf(t("y").copy(title = "pl copy"), t("z"))
        val m = libraryTrackMap(lib, liked, pl)
        assertEquals(setOf("x", "y", "z"), m.keys)
        assertEquals("Tx", m["x"]!!.title)
        assertEquals("Ty", m["y"]!!.title)
    }

    @Test fun downloadedPlaylistsShowOnlyOnesWithSongsOnDevice() {
        val e1 = DownloadedPlaylists.Entry("PL1", "Mix", null, listOf("s1", "s2", "s3"), 2L)
        val e2 = DownloadedPlaylists.Entry("PL2", "Empty", null, listOf("q"), 1L)
        val got = libraryDownloadedPlaylists(listOf(e1, e2), mapOf("s3" to t("s3"), "s1" to t("s1")))
        assertEquals(1, got.size)
        assertEquals("PL1", got[0].id)
        assertEquals(listOf("s1", "s3"), got[0].tracks.map { it.id })
        assertEquals(3, got[0].total)
    }

    @Test fun likedRowHasFavouriteTitlesThenLikedVideos() {
        fun b(url: String, fav: Boolean, at: Long, st: OnlineBookmarks.Status = OnlineBookmarks.Status.NONE) =
            OnlineBookmarks.Bookmark("api", url, "N$url", null, emptyMap(), null, st, at, favorite = fav)
        val marks = listOf(b("old", true, 1L), b("not", false, 5L, OnlineBookmarks.Status.WATCHING), b("new", true, 9L))
        val vids = listOf(VideoItem("v1", "V1", 1L, "u://v1", isFavorite = true), VideoItem("v1", "V1", 1L, "u://v1"))
        val got = likedEntries(marks, vids)
        assertEquals(listOf("t_api|new", "t_api|old", "v_v1"), got.map { it.key })
        assertTrue(got.last() is LikedEntry.Video)
    }

    @Test fun nothingLikedNoRow() {
        assertTrue(likedEntries(emptyList(), emptyList()).isEmpty())
    }
}
