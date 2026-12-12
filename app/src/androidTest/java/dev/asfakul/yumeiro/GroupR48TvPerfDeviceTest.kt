/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections

/**
 * r48 item 17 (Android TV performance), on the TV images only: real frame timings (FrameMetrics of the app window)
 * while a remote moves through Home rows and switches tabs on the rail, the way a person browses on a TV.
 * Fails on a frozen frame (>= 700 ms, Android vitals' definition) or when more than 30 % of the frames miss two
 * vsyncs (> 33 ms). p50/p90/p99 and the slowest frames are logged (tag MTDeviceTest, R48_17_*).
 */
@RunWith(AndroidJUnit4::class)
class GroupR48TvPerfDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun log(s: String) = Log.i("MTDeviceTest", s)
    private fun has(tag: String) = runCatching { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
    private fun key(k: String, wait: Long = 220) { FirstRun.shell("input keyevent KEYCODE_$k"); Thread.sleep(wait) }

    @Before fun setUp() {
        assumeTrue("TV performance is measured on the TV images", dev.asfakul.yumeiro.Edition.isTv)
        FirstRun.toTabs(rule)
        runCatching { rule.waitUntil(15_000) { has("tv_nav_rail") } }
        assumeTrue("TV layout did not come up", has("tv_nav_rail"))
    }

    @Test fun remoteBrowsingHasNoFrozenFramesAndLittleJank() {
        rule.waitForIdle(); Thread.sleep(2_000) // first images and shelves settle; start-up is measured elsewhere
        val frames = Collections.synchronizedList(ArrayList<LongArray>()) // [total ns, ui-thread ns]
        val thread = HandlerThread("r48-tv-frames").apply { start() }
        val listener = Window.OnFrameMetricsAvailableListener { _, m, _ ->
            val ui = m.getMetric(FrameMetrics.UNKNOWN_DELAY_DURATION) + m.getMetric(FrameMetrics.INPUT_HANDLING_DURATION) +
                m.getMetric(FrameMetrics.ANIMATION_DURATION) + m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) +
                m.getMetric(FrameMetrics.DRAW_DURATION) + m.getMetric(FrameMetrics.SYNC_DURATION)
            frames += longArrayOf(m.getMetric(FrameMetrics.TOTAL_DURATION), ui)
        }
        rule.runOnUiThread { rule.activity.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper)) }
        try {
            key("DPAD_RIGHT", 400) // from the rail into the page
            repeat(12) { key("DPAD_DOWN") }   // down the Home rows
            repeat(10) { key("DPAD_RIGHT") }  // along one row
            repeat(10) { key("DPAD_LEFT") }
            repeat(12) { key("DPAD_UP") }
            repeat(3) { key("DPAD_LEFT", 300) } // back to the rail
            repeat(4) { key("DPAD_DOWN", 600) } // the rail changes the page as focus moves
            repeat(4) { key("DPAD_UP", 600) }
            Thread.sleep(800)
        } finally {
            rule.runOnUiThread { runCatching { rule.activity.window.removeOnFrameMetricsAvailableListener(listener) } }
            thread.quitSafely()
        }
        val list = synchronized(frames) { frames.toList() }
        val totals = list.map { it[0] / 1_000_000.0 }.sorted()
        fun pct(p: Double) = if (totals.isEmpty()) 0.0 else totals[((totals.size - 1) * p).toInt()]
        val janky = totals.count { it > 33.4 }
        val frozen = totals.count { it >= 700.0 }
        val jankPct = if (totals.isEmpty()) 0.0 else 100.0 * janky / totals.size
        log("R48_17_FRAMES n=${totals.size} p50=%.1f p90=%.1f p99=%.1f max=%.1f janky=%d (%.1f%%) frozen=%d sdk=%d".format(
            pct(0.5), pct(0.9), pct(0.99), totals.lastOrNull() ?: 0.0, janky, jankPct, frozen, android.os.Build.VERSION.SDK_INT))
        log("R48_17_SLOWEST " + list.sortedByDescending { it[0] }.take(8).joinToString { "total=%.0f ui=%.0f".format(it[0] / 1e6, it[1] / 1e6) })
        assertTrue("no frames were measured", totals.size >= 30)
        assertTrue("frozen frames while browsing with the remote: $frozen", frozen == 0)
        // The CI TV images draw with a software GPU (median frame ~150 ms on any app), so two-vsync jank is only
        // judged on real hardware (MANUAL_TESTS M48-11); frozen frames are judged everywhere.
        val softwareGpu = android.os.Build.HARDWARE.let { it.contains("ranchu") || it.contains("goldfish") } ||
            android.os.Build.FINGERPRINT.contains("generic")
        if (!softwareGpu) assertTrue("%.1f%% of frames took longer than two vsyncs".format(jankPct), jankPct <= 30.0)
        else log("R48_17_JANK_NOT_JUDGED software GPU, jank=%.1f%%".format(jankPct))
        log("R48_17_RESULT PASS")
    }
}
