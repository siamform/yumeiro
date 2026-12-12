/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.data.model.AudioTrack
import dev.asfakul.yumeiro.ui.screens.library.likedSongs
import dev.asfakul.yumeiro.youtube.music.DownloadedPlaylists
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** r48 item 25: Library music — Liked songs match Music > Favorites; downloaded playlists are kept. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [36])
class MusicLibraryTest {
    private fun t(id: String, fav: Boolean) = AudioTrack(id, "Song $id", "Artist", "Album", 200_000, "file:///nope/$id.mp3", isFavorite = fav)

    @Test fun likedSongsIncludeOnlineFavoritesOnce() {
        val local = listOf(t("a", true), t("b", false), t("c", true))
        val outside = listOf(t("yt1", true), t("a", true), t("tg2", true))
        assertEquals(listOf("a", "c", "yt1", "tg2"), likedSongs(local, outside).map { it.id })
        assertEquals(listOf("a", "c"), likedSongs(local, emptyList()).map { it.id })
    }

    @Test fun addToPlaylistPickerHidesTheLikedList() {
        val pl = listOf(
            dev.asfakul.yumeiro.data.model.Playlist(id = "favorites_default", name = "Favorite Tracks", trackIds = listOf("a")),
            dev.asfakul.yumeiro.data.model.Playlist(id = "p1", name = "Gym", trackIds = emptyList()),
            dev.asfakul.yumeiro.data.model.Playlist(id = "p1", name = "Gym", trackIds = emptyList()),
        )
        assertEquals(listOf("p1"), dev.asfakul.yumeiro.ui.components.pickablePlaylists(pl).map { it.id })
    }

    @Test fun downloadedPlaylistRoundTripsNewestFirstAndPlaysInOrder() {
        val e1 = DownloadedPlaylists.Entry("VL1", "Road trip", null, listOf("s1", "s2", "s3"), 1)
        val e2 = DownloadedPlaylists.Entry("VL2", "Focus", "https://i/x.jpg", listOf("s9"), 2)
        val list = DownloadedPlaylists.upsert(DownloadedPlaylists.upsert(emptyList(), e1), e2)
        assertEquals(listOf("VL2", "VL1"), list.map { it.browseId })
        assertEquals(list, DownloadedPlaylists.decode(DownloadedPlaylists.encode(list)))
        // Re-downloading refreshes the entry instead of adding a duplicate.
        assertEquals(listOf("VL1", "VL2"), DownloadedPlaylists.upsert(list, e1.copy(at = 3)).map { it.browseId })
        // Only songs on the device, in the playlist's order.
        assertEquals(listOf("S3", "S1"), DownloadedPlaylists.onDevice(e1.copy(ids = listOf("s3", "s2", "s1")), mapOf("s1" to "S1", "s3" to "S3")))
        assertEquals(emptyList<DownloadedPlaylists.Entry>(), DownloadedPlaylists.decode("not json"))
    }

    @Test fun rememberPersistsAcrossReload() {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>()
        DownloadedPlaylists.remember(c, "VLx", "Mix", null, listOf("a", "b", "a"))
        val saved = DownloadedPlaylists.all.value.first()
        assertEquals("VLx", saved.browseId); assertEquals(listOf("a", "b"), saved.ids)
        DownloadedPlaylists.forget(c, "VLx")
        assertEquals(0, DownloadedPlaylists.all.value.count { it.browseId == "VLx" })
    }
}
