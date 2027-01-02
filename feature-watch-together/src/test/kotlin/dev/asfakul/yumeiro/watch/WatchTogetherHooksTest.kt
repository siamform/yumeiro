/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.watch

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Restructure P2-16: WatchTogether's four app hooks (features/watch.md level 2, migration contract).
 * Unset, they do nothing harmful; set, the room reads this phone's player through [WatchTogether.nowPlaying] and opens
 * the room's title through [WatchTogether.openTitle], in the order the code had before the move.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WatchTogetherHooksTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val saved = listOf(WatchTogether.nowPlaying, WatchTogether.openTitle, WatchTogether.showError, WatchTogether.cloudHost)

    @After fun tearDown() {
        WatchTogether.leave(ctx)
        @Suppress("UNCHECKED_CAST")
        run {
            WatchTogether.nowPlaying = saved[0] as () -> WatchTogether.Now?
            WatchTogether.openTitle = saved[1] as suspend (Context, WatchTogether.RoomState, () -> Unit, () -> Long) -> WatchTogether.Open
            WatchTogether.showError = saved[2] as (Context, String) -> Unit
            WatchTogether.cloudHost = saved[3] as String
        }
    }

    @Test fun unsetHooksAreHarmless() {
        assertNull(WatchTogether.nowPlaying())
        assertEquals("", WatchTogether.cloudHost)
        WatchTogether.showError(ctx, "nothing happens")
        val r = kotlinx.coroutines.runBlocking {
            WatchTogether.openTitle(ctx, WatchTogether.RoomState(api = "Hub", url = "u"), { error("onFound must not run") }, { 0L })
        }
        assertEquals(WatchTogether.Open.NO_SOURCE, r)
    }

    @Test fun theHostPublishesWhatNowPlayingReports() {
        WatchTogether.nowPlaying = { WatchTogether.Now(api = "Hub", url = "https://x/show", version = "sub", index = 2, title = "Show · E3") }
        WatchTogether.host(ctx, "")
        val st = WatchTogether.status.value
        assertEquals(WatchTogether.Role.HOST, st.role)
        // The module's own string (moved from :app), read through tr.
        assertEquals("Yumeiro room", st.roomName)
        assertEquals(WatchTogether.RoomState(api = "Hub", url = "https://x/show", version = "sub", index = 2, title = "Show · E3"),
            st.state.copy(positionMs = 0, playing = false, at = 0, seq = 0))
    }

    @Test fun aGuestsOtherTitleGoesThroughOpenTitleAndAFailureIsShown() {
        WatchTogether.nowPlaying = { WatchTogether.Now(api = "Hub", url = "https://x/mine", version = "", index = 0, title = "Mine") }
        val calls = CopyOnWriteArrayList<String>()
        WatchTogether.openTitle = { _, room, onFound, targetAt ->
            calls += "open ${room.api} ${room.url} ${room.index}"
            onFound(); calls += "found"
            targetAt(); calls += "target"
            WatchTogether.Open.FAILED
        }
        WatchTogether.host(ctx, "room")
        val st = WatchTogether.status.value
        val port = st.address.substringAfterLast(':').toInt()
        val body = WatchTogether.RoomState(api = "Hub", url = "https://x/theirs", index = 4, title = "Theirs").toJson().toString()
        OkHttpClient().newCall(Request.Builder().url("http://127.0.0.1:$port/action").header("x-room-code", st.code)
            .post(body.toRequestBody("application/json".toMediaType())).build()).execute().use { assertEquals(200, it.code) }
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline && WatchTogether.status.value.message == null) Thread.sleep(20)
        assertEquals(listOf("open Hub https://x/theirs 4", "found", "target"), calls.toList())
        assertEquals("Couldn't open Theirs", WatchTogether.status.value.message)
        assertTrue(WatchTogether.status.value.role == WatchTogether.Role.HOST)
    }
}
