/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.telegram.td.TdFileSource
import dev.asfakul.yumeiro.online.telegram.td.TdHub
import dev.asfakul.yumeiro.player.PlaybackDiagnostics
import dev.asfakul.yumeiro.player.PlaybackSession
import dev.asfakul.yumeiro.stream.StreamFormat
import dev.asfakul.yumeiro.stream.StreamRequest
import dev.asfakul.yumeiro.stream.local.LocalStreamServer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * r49 item 43 ("Yumeiro buffers most of the time on Telegram videos"). The TDLib stand-in now behaves like TDLib on a
 * play window: it stops at the end of `limit`, and a download that had stopped needs a moment before bytes flow again
 * (a fresh request to Telegram's data centre). The rest is the real app: [TdFileSource] with a play window, the loopback
 * [LocalStreamServer] and the default player. The window is scaled to the 9.7 MB, 60 s test video (1 MB window, the
 * same proportions as the real 32 MB one); the link is about twice the video's bitrate, so a player that keeps TDLib
 * busy never stalls. Before the fix the next window was asked only after TDLib went idle at the end of the last one:
 * every window boundary cost a restart and the player stalled again and again.
 */
@RunWith(AndroidJUnit4::class)
class GroupR49TelegramSmoothDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun log(s: String) = Log.i("YuR49Tg", s)
    private var td: TdLikeFiles? = null
    private val mb = 1024L * 1024

    @After fun tearDown() { td?.stop(); rule.runOnUiThread { PlaybackSession.releaseNow() } }

    private fun <T> onUi(f: (Player) -> T): T? { var r: T? = null; rule.runOnUiThread { r = PlaybackSession.playerForTest?.let(f) }; return r }

    private fun open(bytes: ByteArray, ratePerSecond: Long, restartMs: Long): Pair<String, TdFileSource> {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val fake = TdLikeFiles(bytes, File(ctx.cacheDir, "tg-r49-${System.nanoTime()}.mp4"), bytesPerSecond = ratePerSecond, honorLimit = true, restartMs = restartMs).also { td = it }
        val client = TdHub(fake, pollSeconds = 0.2).newClient()
        // The real play window's proportions (32 MB window), scaled to the test video.
        val src = TdFileSource(client, TdLikeFiles.FILE_ID, bytes.size.toLong(), "video/mp4", window = 1 * mb)
        val url = LocalStreamServer.shared.publish(src)
        PlaybackDiagnostics.reset("")
        rule.runOnUiThread {
            dev.asfakul.yumeiro.stream.IncomingMedia.open(ctx, StreamRequest(url = url, title = "Telegram · smooth", format = StreamFormat.PROGRESSIVE))
        }
        return url to src
    }

    private fun bytes() = InstrumentationRegistry.getInstrumentation().context.assets.open("telegram/tg_moov_end.mp4").use { it.readBytes() }

    @Test fun a_playsThroughWithoutStallingAtWindowEnds() {
        FirstRun.toTabs(rule)
        rule.waitUntil(30_000) { FirstRun.hasNav(rule, "nav_tab_yumix") }
        val (url, src) = open(bytes(), ratePerSecond = 320L * 1024, restartMs = 4_000)
        val started = runCatching { rule.waitUntil(45_000) { PlaybackDiagnostics.state.value.firstFrame }; true }.getOrDefault(false)
        assertTrue("never reached the first frame · error=${PlaybackDiagnostics.state.value.error}", started)
        // Start-up ends at the player's first READY; from then on, watch 40 s and count every return to buffering.
        rule.waitUntil(20_000) { onUi { it.playbackState } == Player.STATE_READY }
        var stalls = 0; var stalledMs = 0L; var wasBuffering = false
        val t0 = SystemClock.elapsedRealtime()
        val until = t0 + 40_000
        while (SystemClock.elapsedRealtime() < until) {
            val st = onUi { it.playbackState } ?: Player.STATE_IDLE
            val buffering = st == Player.STATE_BUFFERING
            if (buffering && !wasBuffering) {
                stalls++
                log("GR49_TG_A stall at ${SystemClock.elapsedRealtime() - t0} ms position=${onUi { it.currentPosition }} buffered=${onUi { it.bufferedPosition }} restarts=${td?.restarts?.get()}")
            }
            if (buffering) stalledMs += 200
            wasBuffering = buffering
            if (st == Player.STATE_ENDED) break
            SystemClock.sleep(200)
        }
        val pos = onUi { it.currentPosition } ?: -1L
        FirstRun.shot("gr49tg_smooth")
        log("GR49_TG_A stalls=$stalls stalledMs=$stalledMs position=$pos restarts=${td?.restarts?.get()} requests=${td?.requests?.get()} error=${PlaybackDiagnostics.state.value.error}")
        LocalStreamServer.shared.unpublish(url); src.close()
        assertTrue("Telegram video stalled $stalls times (${stalledMs} ms) in 40 s; TDLib restarted ${td?.restarts?.get()} times", stalls == 0)
        assertTrue("playback did not move on: $pos", pos > 30_000)
        log("GR49_TG_A_RESULT PASS")
    }
}
