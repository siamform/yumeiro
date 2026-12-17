/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.player.PlaybackDiagnostics
import dev.asfakul.yumeiro.player.PlaybackSession
import dev.asfakul.yumeiro.player.PlayerSettings
import dev.asfakul.yumeiro.stream.IncomingMedia
import dev.asfakul.yumeiro.stream.StreamRequest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * r53 item 21: the centre player controls are round translucent glass buttons: previous / rewind / forward / next 52 dp
 * circles, play / pause an 80 dp circle (D53-11).
 */
@RunWith(AndroidJUnit4::class)
class R53Item21DeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = inst.targetContext
    private lateinit var server: MockWebServer

    @Before fun setUp() {
        val clip = inst.context.assets.open("yumeiro_skip_2950.mp4").use { it.readBytes() }
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.url.encodedPath != "/v.mp4") return MockResponse.Builder().code(404).build()
                val range = request.headers["Range"]
                val start = range?.removePrefix("bytes=")?.substringBefore('-')?.toLongOrNull() ?: 0L
                if (start >= clip.size) return MockResponse.Builder().code(416).addHeader("Content-Range", "bytes */${clip.size}").build()
                val end = (range?.substringAfter('-', "")?.toLongOrNull() ?: (clip.size - 1L)).coerceAtMost(clip.size - 1L)
                return MockResponse.Builder().code(if (range != null) 206 else 200)
                    .addHeader("Content-Type", "video/mp4").addHeader("Accept-Ranges", "bytes")
                    .apply { if (range != null) addHeader("Content-Range", "bytes $start-$end/${clip.size}") }
                    .body(Buffer().write(clip, start.toInt(), (end - start + 1).toInt())).build()
            }
        }
        server.start()
        dev.asfakul.yumeiro.profiles.Profiles.init(ctx)
        PlayerSettings.init(ctx)
        rule.runOnUiThread { PlaybackSession.releaseNow() }
        FirstRun.toTabs(rule)
        PlaybackDiagnostics.reset("")
    }

    @After fun tearDown() {
        runCatching { rule.runOnUiThread { PlaybackSession.releaseNow() } }
        runCatching { server.close() }
    }

    private fun has(tag: String) = rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty()
    private fun wait(what: String, ms: Long = 20_000, cond: () -> Boolean) {
        val ok = runCatching { rule.waitUntil(ms) { cond() }; true }.getOrDefault(false)
        if (!ok) FirstRun.shot("r53_item21_fail")
        assertTrue("$what (after ${ms}ms) · ${FirstRun.onScreen(rule)}", ok)
    }
    private fun tap(tag: String) {
        wait("tap $tag") { has(tag) }
        rule.onAllNodesWithTag(tag, true)[0].also { n -> runCatching { n.performScrollTo() } }.performClick()
        rule.waitForIdle()
    }
    private fun showControls(tag: String) {
        repeat(5) {
            if (has(tag)) return
            if (!has("video_more_btn")) runCatching { rule.onAllNodesWithTag("video_player_root", true)[0].performClick() }
            if (runCatching { rule.waitUntil(3_000) { has(tag) }; true }.getOrDefault(false)) return
        }
    }

    private fun sizeDp(tag: String): Pair<Float, Float> {
        val b = rule.onAllNodesWithTag(tag, true)[0].fetchSemanticsNode().boundsInRoot
        val d = ctx.resources.displayMetrics.density
        return b.width / d to b.height / d
    }

    @Test fun centreControlsAreRoundGlass() {
        val url = "http://${server.hostName}:${server.port}/v.mp4"
        rule.runOnUiThread { IncomingMedia.open(ctx, StreamRequest(url = url, title = "Round controls", subtitles = emptyList()), id = "7053021") }
        wait("first frame", 60_000) { PlaybackDiagnostics.state.value.firstFrame }
        rule.runOnUiThread { PlaybackSession.playerForTest?.pause() }
        showControls("video_rewind_10s_btn_tile")
        wait("centre controls") { has("video_rewind_10s_btn_tile") && has("video_play_pause_btn") }
        FirstRun.shot("r53_item21_controls")
        for (tag in listOf("video_rewind_10s_btn_tile", "video_forward_10s_btn_tile")) {
            val (w, h) = sizeDp(tag)
            assertTrue("$tag is a 52 dp circle tile (was ${w}x$h dp)", kotlin.math.abs(w - 52f) < 1.5f && kotlin.math.abs(h - 52f) < 1.5f)
        }
        val (pw, ph) = sizeDp("video_play_pause_btn")
        assertTrue("play / pause is an 80 dp circle (was ${pw}x$ph dp)", kotlin.math.abs(pw - 80f) < 1.5f && kotlin.math.abs(ph - 80f) < 1.5f)
    }
}
