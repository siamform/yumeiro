/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.os.Debug
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.player.PlaybackDiagnostics
import dev.asfakul.yumeiro.player.PlaybackSession
import dev.asfakul.yumeiro.stream.IncomingMedia
import dev.asfakul.yumeiro.stream.StreamRequest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * r61 crash log `native crash-1797657737584` (2.7.1, Galaxy A35, Android 14): the app closed after about 25 minutes of
 * playback with PSS at 1012 MB, after four "free memory while in use" warnings. This test plays a real network video
 * for [MINUTES] minutes and logs memory every 30 s (total, Java, native, graphics) plus any WebView attached to the
 * window. The log (tag `YuSoak`, files/stress/soak.txt) shows whether memory climbs while a video plays.
 */
@RunWith(AndroidJUnit4::class)
class R61PlaybackSoakDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val log = StringBuilder()

    @Before fun clean() {
        rule.runOnUiThread { PlaybackSession.releaseNow() }
        PlaybackDiagnostics.reset("")
    }

    private fun webViews(v: View?): Int = when (v) {
        is WebView -> 1
        is ViewGroup -> (0 until v.childCount).sumOf { webViews(v.getChildAt(it)) }
        else -> 0
    }

    private fun sample(label: String): Int {
        val m = Debug.MemoryInfo()
        Debug.getMemoryInfo(m)
        var attached = 0
        rule.runOnUiThread { attached = webViews(rule.activity.window.decorView) }
        val s = m.memoryStats
        val line = "$label pss=${m.totalPss / 1024}MB java=${(s["summary.java-heap"] ?: "0").toInt() / 1024}MB " +
            "native=${(s["summary.native-heap"] ?: "0").toInt() / 1024}MB graphics=${(s["summary.graphics"] ?: "0").toInt() / 1024}MB " +
            "webViewsAttached=$attached playing=${PlaybackSession.alive}"
        Log.i("YuSoak", line)
        log.append(line).append('\n')
        return m.totalPss / 1024
    }

    @Test fun memoryStaysFlatWhileAVideoPlays() {
        PlaybackDiagnostics.reset("")
        rule.runOnUiThread {
            IncomingMedia.open(ctx, StreamRequest(url = "https://storage.googleapis.com/exoplayer-test-media-1/mp4/frame-counter-one-hour.mp4", title = "Soak"))
        }
        rule.waitUntil(75_000) { PlaybackDiagnostics.state.value.firstFrame || PlaybackDiagnostics.state.value.error != null }
        assertTrue("first frame: ${PlaybackDiagnostics.state.value}", PlaybackDiagnostics.state.value.firstFrame)
        Thread.sleep(30_000)
        val start = sample("t=0.5m")
        var last = start
        for (i in 1..MINUTES * 2) {
            Thread.sleep(30_000)
            last = sample("t=${0.5 + i * 0.5}m")
        }
        File(ctx.filesDir, "stress").apply { mkdirs() }.resolve("soak.txt").writeText(log.toString())
        Log.i("YuSoak", "growth=${last - start}MB over $MINUTES min")
        assertTrue("PSS grew ${last - start} MB in $MINUTES minutes of playback:\n$log", last - start < MAX_GROWTH_MB)
    }

    private companion object {
        const val MINUTES = 12
        const val MAX_GROWTH_MB = 120
    }
}
