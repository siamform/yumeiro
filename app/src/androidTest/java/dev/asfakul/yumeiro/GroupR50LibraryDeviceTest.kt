/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.data.model.AudioTrack
import dev.asfakul.yumeiro.online.OnlineBookmarks
import dev.asfakul.yumeiro.online.OnlineItem
import dev.asfakul.yumeiro.online.download.OnlineDownloads
import dev.asfakul.yumeiro.ui.viewmodel.MainViewModel
import dev.asfakul.yumeiro.youtube.music.DownloadedPlaylists
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * r50 items 25 / 48 in the real app (owner: "remove the Liked songs section; songs added to playlists and all liked
 * items must show in Library; downloaded playlists in Library"):
 *  - no "Liked songs" hero; a Liked section lists a liked YouTube Music song (outside the library);
 *  - a YouTube Music song added to a playlist from its song sheet path shows in that playlist;
 *  - a downloaded playlist with a song on the device shows under Downloaded playlists;
 *  - the Video tab's Liked row shows a Favorite-only title.
 * Log tag YuR50Lib; R50LIB_RESULT PASS. Shots r50_lib_*.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50LibraryDeviceTest {
    @get:Rule(order = 0) val hang = HangDumpRule()
    @get:Rule(order = 1) val perms = StartupPermissionsRule()
    @get:Rule(order = 2) val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val liked = AudioTrack("yt:r50likedA", "R50 Liked Song", "R50 Artist", "YouTube Music", 200_000L, "https://music.youtube.com/watch?v=r50likedA")
    private val inList = AudioTrack("yt:r50listB", "R50 Playlist Song", "R50 Artist", "YouTube Music", 180_000L, "https://music.youtube.com/watch?v=r50listB")
    private val show = OnlineItem("R50 Fav Show", "r50fav://show", "R50FavApi", null)
    private val dl = OnlineDownloads.Item(
        id = "r50-dl-song", title = "R50 Saved Song", api = "youtube", titleUrl = "https://music.youtube.com/watch?v=r50dlC", episodeLabel = "R50 Artist",
        posterUrl = null, posterHeaders = emptyMap(), url = "https://r50.invalid/a.m4a", isHls = false, headers = emptyMap(), fileName = "r50.m4a",
        status = OnlineDownloads.Status.DONE, kind = OnlineDownloads.Kind.YT_AUDIO, ytId = "r50dlC",
    )

    private fun log(s: String) = Log.i("YuR50Lib", s)
    private fun vm() = ViewModelProvider(rule.activity)[MainViewModel::class.java]
    private fun has(tag: String) = rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty()
    private fun hasText(t: String) = rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun settle(ms: Long = 900) { rule.waitForIdle(); SystemClock.sleep(ms); rule.waitForIdle() }
    private fun wait(what: String, ms: Long = 20_000, ok: () -> Boolean) {
        val done = runCatching { rule.waitUntil(ms) { runCatching(ok).getOrDefault(false) }; true }.getOrDefault(false)
        if (!done) FirstRun.shot("r50_lib_fail_" + what.filter { it.isLetterOrDigit() }.take(30))
        assertTrue("$what (after ${ms}ms) · ${FirstRun.onScreen(rule)}", done)
    }
    private fun scrollTo(list: String, tag: String) { runCatching { rule.onNodeWithTag(list, true).performScrollToNode(hasTestTag(tag)) }; settle(400) }

    @After fun clean() {
        runCatching { OnlineBookmarks.remove(ctx, show.api, show.url) }
        runCatching { DownloadedPlaylists.forget(ctx, "PLR50MIX") }
        runCatching { OnlineDownloads.setItemsForTest(ctx, emptyList()); OnlineDownloads.flushForTests() }
        runCatching {
            val v = vm()
            if (v.favoriteOutsideTracks.value.any { it.id == liked.id }) v.onToggleFavorite(liked)
            v.playlists.value.filter { it.name == "R50 list" }.forEach { v.deletePlaylist(it.id) }
        }
    }

    @Test fun libraryShowsLikedPlaylistAndDownloadedSongs() {
        FirstRun.toTabs(rule)
        val v = vm()
        // Seed through the app's own paths: like a song outside the library, add another one to a playlist from
        // the song sheet's Add to playlist (openAddToPlaylistTracks), keep a downloaded playlist with one song saved.
        rule.runOnUiThread { v.onToggleFavorite(liked) }
        wait("liked outside song kept") { v.favoriteOutsideTracks.value.any { it.id == liked.id } }
        rule.runOnUiThread { v.createPlaylist("R50 list") }
        wait("playlist made") { v.playlists.value.any { it.name == "R50 list" } }
        val pl = v.playlists.value.first { it.name == "R50 list" }
        rule.runOnUiThread { v.openAddToPlaylistTracks(listOf(inList)) }
        wait("add-to-playlist dialog") { v.showAddToPlaylistDialog.value }
        rule.runOnUiThread { v.addTracksToPlaylist(pl.id, listOf(inList.id)) }
        wait("song in the playlist") { v.playlists.value.first { it.id == pl.id }.trackIds.contains(inList.id) }
        wait("outside playlist song kept") { v.playlistOutsideTracks.value.any { it.id == inList.id } }
        OnlineDownloads.setItemsForTest(ctx, listOf(dl)); OnlineDownloads.flushForTests()
        DownloadedPlaylists.remember(ctx, "PLR50MIX", "R50 Mix", null, listOf("r50dlC", "r50missing"))
        OnlineBookmarks.toggleFavorite(ctx, show)
        assertTrue(OnlineBookmarks.get(show.api, show.url)?.favorite == true)

        wait("bar") { FirstRun.hasNav(rule, "nav_tab_library") }
        FirstRun.clickTag(rule, "nav_tab_library"); settle()
        wait("Library page") { has("library_screen_root") }

        // Video tab: the Liked row with the Favorite-only title.
        FirstRun.tapVisible(rule, "library_tab_video"); settle()
        scrollTo("library_video", "lib_liked_videos")
        wait("Liked row on the Video tab") { has("lib_liked_videos") && has("lib_liked_title") && hasText("R50 Fav Show") }
        FirstRun.shot("r50_lib_1_video_liked")

        FirstRun.tapVisible(rule, "library_tab_music"); settle()
        wait("Music tab") { has("library_music") }
        assertTrue("Your music overview card", has("lib_music_card"))
        assertFalse("no Liked songs hero", has("lib_fav_card") || hasText("Liked songs"))
        scrollTo("library_music", "lib_liked_song_${liked.id}")
        wait("Liked section lists the YouTube Music song") { has("lib_play_liked") && has("lib_liked_song_${liked.id}") }
        FirstRun.shot("r50_lib_2_liked")
        scrollTo("library_music", "lib_downloaded_playlists")
        wait("Downloaded playlists") { has("lib_dl_playlist_PLR50MIX") && hasText("1 of 2") }
        FirstRun.shot("r50_lib_3_downloaded")
        scrollTo("library_music", "playlist_item_${pl.id}")
        FirstRun.tapVisible(rule, "playlist_item_${pl.id}"); settle()
        wait("playlist page lists the YouTube Music song") { has("playlist_detail_view") && hasText("R50 Playlist Song") }
        FirstRun.shot("r50_lib_4_playlist")
        log("R50LIB_RESULT PASS")
    }
}
