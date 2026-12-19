/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.data.model.VideoItem
import dev.asfakul.yumeiro.online.download.DownloadSettings
import dev.asfakul.yumeiro.online.download.OnlineDownloads
import dev.asfakul.yumeiro.player.PlaybackSession
import dev.asfakul.yumeiro.player.PlaybackTimings
import dev.asfakul.yumeiro.ui.screens.downloads.DownloadsNav
import dev.asfakul.yumeiro.ui.viewmodel.MainViewModel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * r62 item 28a (owner: "a downloaded video still shows loading, and seeking to another timestamp takes time").
 *
 * Measured as a person feels it, with real input (UiAutomation taps, not Compose test actions that first wait for
 * the app to be idle): from the finger leaving the glass to the first picture at the new place, rendered by the
 * player ([PlaybackTimings], render time taken on the playback thread). The file is the r57 720p H.264 + AAC asset
 * with a key frame every 10 s, saved as a finished download.
 *  a) opened from Downloads (as a person does): tap on the episode → first frame < [START_MS];
 *     then double-tap forward, forward, back: each jump → first frame at the new place < [SEEK_MS].
 *  b) opened over the home tabs (the r58 case: Yumix drew under the full-screen player): same bars.
 * The spinner time (what was seen as "loading") is logged. Markers: R62PLAY <case> ... and R62PLAY_RESULT PASS|FAIL.
 */
@RunWith(AndroidJUnit4::class)
@org.junit.FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
class R62OfflinePlayDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun log(s: String) = Log.i("R62PLAY", s)

    private val item = OnlineDownloads.Item(
        "r62-offline-1", "R62 Offline Show", "R62Api", "u-r62", "Episode 1", null, emptyMap(), "", false, emptyMap(), "Ep 1.mp4",
        status = OnlineDownloads.Status.DONE, bytes = 4096, total = 4096, kind = OnlineDownloads.Kind.EPISODE, folder = "R62 Offline Show", order = 0,
        finishedAt = System.currentTimeMillis() - 60_000, quality = "720p",
    )
    private var before: List<OnlineDownloads.Item> = emptyList()
    private var tipsBefore = true

    private fun has(tag: String) = rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty()
    private fun hasText(t: String) = rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    // r63: waits go through rule.waitUntil. The Compose test runner moves the app's frames and effects on only while
    // the test syncs with it; plain Thread.sleep loops left the player screen unbuilt for ~30 s (run 50490023937:
    // ExoPlayer Init only when the failure message synced, then open -> first frame 579-721 ms). waitUntil polls
    // without waiting for the app to be idle, so a busy app is still timed as a person feels it.
    private fun wait(what: String, ms: Long = 30_000, cond: () -> Boolean) {
        val ok = runCatching { rule.waitUntil(ms) { runCatching(cond).getOrDefault(false) }; true }.getOrDefault(false)
        assertTrue("$what (after ${ms}ms) · ${FirstRun.onScreen(rule)}", ok)
    }
    private fun pause(ms: Long) { val until = SystemClock.uptimeMillis() + ms; runCatching { rule.waitUntil(ms + 5_000) { SystemClock.uptimeMillis() > until } } }
    private fun vm() = ViewModelProvider(rule.activity)[MainViewModel::class.java]
    private fun position(): Long { var p = -1L; inst.runOnMainSync { p = PlaybackSession.playerForTest?.currentPosition ?: -1L }; return p }

    @Before fun setUp() {
        DownloadSettings.init(ctx); OnlineDownloads.ensureLoaded(ctx)
        tipsBefore = DownloadSettings.showTips.value; DownloadSettings.setShowTips(ctx, false)
        before = OnlineDownloads.items.value
        val out = OnlineDownloads.fileOf(ctx, item)
        out.parentFile?.mkdirs()
        inst.context.assets.open("r57_longgop720.mp4").use { i -> out.outputStream().use { i.copyTo(it) } }
        OnlineDownloads.setItemsForTest(ctx, listOf(item.copy(bytes = out.length(), total = out.length())))
    }

    @After fun tearDown() {
        runCatching { rule.runOnUiThread { runCatching { vm().closeVideoPlayer() }; PlaybackSession.releaseNow() } }
        runCatching { OnlineDownloads.removeFiles(OnlineDownloads.fileOf(ctx, item)) }
        OnlineDownloads.setItemsForTest(ctx, before)
        DownloadSettings.setShowTips(ctx, tipsBefore)
    }

    /** Uptime → elapsedRealtime (PlaybackTimings' clock). */
    private fun toRealtime(uptime: Long) = uptime + (SystemClock.elapsedRealtime() - SystemClock.uptimeMillis())

    private fun bounds(tag: String): Rect = rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().first().boundsInWindow

    private fun screenXY(r: Rect, fx: Float, fy: Float): Pair<Float, Float> {
        val win = IntArray(2)
        inst.runOnMainSync { rule.activity.window.decorView.getLocationOnScreen(win) }
        return (win[0] + r.left + r.width * fx) to (win[1] + r.top + r.height * fy)
    }

    /** One real tap; returns the up event's time (elapsedRealtime). Not synchronous: a busy app gets it late, as a finger's. */
    private fun tap(x: Float, y: Float): Long {
        val down = SystemClock.uptimeMillis()
        inject(MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0))
        Thread.sleep(40)
        val up = SystemClock.uptimeMillis()
        inject(MotionEvent.obtain(down, up, MotionEvent.ACTION_UP, x, y, 0))
        return toRealtime(up)
    }

    private fun inject(e: MotionEvent) {
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        inst.uiAutomation.injectInputEvent(e, false)
        e.recycle()
    }

    private fun doubleTap(fx: Float): Long {
        val (x, y) = screenXY(bounds("video_player_root"), fx, 0.5f)
        tap(x, y)
        Thread.sleep(70)
        return tap(x, y)
    }

    private data class Jump(val case: String, val ms: Long, val pos: Long)

    /** A double tap at [fx] of the player's width; the time to the first frame of the seek it made. */
    private fun jump(case: String, fx: Float): Jump {
        val n = PlaybackTimings.finishedSeeks.size
        val from = position()
        val t = doubleTap(fx)
        runCatching { rule.waitUntil(15_000) { PlaybackTimings.finishedSeeks.size > n } }
        val s = PlaybackTimings.finishedSeeks.getOrNull(n)
        val ms = if (s == null) -1L else s.frameAt - t
        val pos = position()
        log("R62PLAY $case ms=$ms player=${s?.ms} from=$from to=${s?.toMs} pos=$pos spinner=${PlaybackTimings.spinnerTotalMs}ms/${PlaybackTimings.spinnerShows}")
        return Jump(case, ms, pos)
    }

    private fun jumps(prefix: String): List<Pair<String, Boolean>> {
        val out = ArrayList<Pair<String, Boolean>>()
        for ((case, fx) in listOf("$prefix-fwd1" to 0.85f, "$prefix-fwd2" to 0.85f, "$prefix-back" to 0.15f)) {
            var j = jump(case, fx)
            // A double tap lost to the input pipeline (no seek at all) is made once more; a slow seek is not retried.
            if (j.ms < 0L) { log("R62PLAY $case no seek, once more"); j = jump(case, fx) }
            out += case to (j.ms in 0..SEEK_MS)
            pause(1_200)
        }
        return out
    }

    private fun finish(name: String, results: List<Pair<String, Boolean>>) {
        val ok = results.all { it.second }
        log("R62PLAY_RESULT $name ${if (ok) "PASS" else "FAIL"} $results spinner=${PlaybackTimings.spinnerTotalMs}ms/${PlaybackTimings.spinnerShows}")
        assertTrue("item 28a $name: $results", ok)
    }

    @Test fun a_fromDownloadsStartsAndSeeksAtOnce() {
        FirstRun.toTabs(rule)
        rule.runOnUiThread { PlaybackSession.releaseNow(); PlaybackTimings.opened() }
        rule.runOnUiThread { DownloadsNav.open() }
        wait("downloads page") { has("downloads_screen") }
        wait("show folder", 15_000) { hasText("R62 Offline Show") }
        if (!has("library_download")) rule.onAllNodesWithText("R62 Offline Show", substring = true, useUnmergedTree = true)[0].performClick()
        wait("episode row", 15_000) { has("library_download") }
        pause(1_500) // the page settles, as a person reads it before tapping
        val (x, y) = screenXY(bounds("library_download"), 0.5f, 0.5f)
        val t = tap(x, y)
        wait("first frame", 30_000) { PlaybackTimings.firstFrameAt > 0L }
        val start = PlaybackTimings.firstFrameAt - t
        log("R62PLAY a-start ms=$start player=${PlaybackTimings.startMs}")
        wait("player shown", 10_000) { has("video_player_root") }
        pause(1_500)
        finish("a", listOf("a-start" to (start in 0..START_MS)) + jumps("a"))
    }

    @Test fun b_overHomeTabsStartsAndSeeksAtOnce() {
        FirstRun.toTabs(rule)
        rule.runOnUiThread { PlaybackSession.releaseNow(); PlaybackTimings.opened() }
        pause(1_500)
        val file = OnlineDownloads.fileOf(ctx, item)
        val v = VideoItem(id = "r62-play", title = "R62 play", durationMs = 40_000L, uri = Uri.fromFile(file).toString(), playbackPositionMs = 0L)
        var t = 0L
        rule.runOnUiThread { t = SystemClock.elapsedRealtime(); vm().playVideo(v) }
        wait("first frame", 30_000) { PlaybackTimings.firstFrameAt > 0L }
        val start = PlaybackTimings.firstFrameAt - t
        log("R62PLAY b-start ms=$start player=${PlaybackTimings.startMs}")
        wait("player shown", 10_000) { has("video_player_root") }
        pause(1_500)
        finish("b", listOf("b-start" to (start in 0..START_MS)) + jumps("b"))
    }

    private companion object {
        const val START_MS = 500L
        const val SEEK_MS = 500L
    }
}
