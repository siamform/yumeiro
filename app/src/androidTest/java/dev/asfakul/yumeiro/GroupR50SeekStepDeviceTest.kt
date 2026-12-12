/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.setContent
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.newTvSeriesSearchResponse
import com.lagradost.cloudstream3.newAnimeSearchResponse
import androidx.compose.ui.test.onAllNodesWithText
import dev.asfakul.yumeiro.online.AudioLanguages
import dev.asfakul.yumeiro.online.OnlineHistory
import dev.asfakul.yumeiro.online.OnlineDetail
import dev.asfakul.yumeiro.player.VideoPrefs
import com.lagradost.cloudstream3.addEpisodes
import com.lagradost.cloudstream3.newAnimeLoadResponse
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import dev.asfakul.yumeiro.online.OnlineRepository
import dev.asfakul.yumeiro.online.OnlineSession
import dev.asfakul.yumeiro.online.OtherSources
import dev.asfakul.yumeiro.player.PlaybackDiagnostics
import dev.asfakul.yumeiro.player.PlaybackSession
import dev.asfakul.yumeiro.player.PlayerSettings
import dev.asfakul.yumeiro.sources.SourceHub
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * r50 item 12 (owner: a seek length like CloudStream's, 42 or 85 s instead of the fixed 10 s; keep what works) on a
 * device, with a local extension (no live site):
 *  a) Settings → Player controls: Custom seek step 42 is kept; Custom quick skip 77 is kept; 10 s is the default;
 *  b) in the player, double tap on the right jumps by the chosen step (7 s here, not 10 s).
 * Log tag YuR50Seek; R50SEEK_RESULT_<x> PASS.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50SeekStepDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun log(s: String) = Log.i("YuR50Seek", s)

    private lateinit var clip: ByteArray
    private lateinit var banner: ByteArray
    private lateinit var server: ServerSocket
    private val artHits = CopyOnWriteArrayList<String>()
    @Volatile private var running = true
    private var hubWasOn = true
    private var fullWas = false

    private class SubDub(base: String) : MainAPI() {
        override var name = "YuR50 SubDub"
        override var mainUrl = base
        override val supportedTypes = setOf(TvType.Anime)
        override suspend fun load(url: String): LoadResponse = newAnimeLoadResponse("R50 player", url, TvType.Anime) {
            backgroundPosterUrl = "$mainUrl/banner.png"
            posterHeaders = mapOf("Referer" to "$mainUrl/yu-r50")
            addEpisodes(DubStatus.Subbed, (1..2).map { e -> newEpisode("$mainUrl/v/sub$e", { episode = e; season = 1; name = "Sub episode $e" }, false) })
            addEpisodes(DubStatus.Dubbed, (1..2).map { e -> newEpisode("$mainUrl/v/dub$e", { episode = e; season = 1; name = "Dub episode $e" }, false) })
        }
        override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
            callback(newExtractorLink("Main", "Main", "$data/clip.mp4") { quality = Qualities.P720.value })
            callback(newExtractorLink("Backup", "Backup", "$data/clip2.mp4") { quality = Qualities.P480.value })
            return true
        }
    }

    @Before fun setUp() {
        clip = inst.context.assets.open("yumeiro_test_clip.mp4").use { it.readBytes() }
        banner = ByteArrayOutputStream().also { o ->
            Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3366CC.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, o)
        }.toByteArray()
        server = ServerSocket(0)
        thread(isDaemon = true, name = "r50-player-server") {
            while (running) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { serve(s) }
            }
        }
        rule.runOnUiThread { PlaybackSession.releaseNow() }
        OtherSources.init(ctx); OtherSources.setMode(ctx, OtherSources.Mode.OFF)
        hubWasOn = dev.asfakul.yumeiro.sources.hub.YumeiroHub.enabled.value
        if (hubWasOn) dev.asfakul.yumeiro.sources.hub.YumeiroHub.setEnabled(ctx, false)
        fullWas = PlayerSettings.startFullscreen.value
        PlayerSettings.setStartFullscreen(ctx, true)
        FirstRun.toTabs(rule)
        FirstRun.dismissPrompts(rule)
        PlaybackDiagnostics.reset("")
    }

    @After fun tearDown() {
        running = false
        runCatching { rule.runOnUiThread { OnlineSession.end(); PlaybackSession.releaseNow() } }
        SourceHub.remove(BRIDGE)
        PlayerSettings.setStartFullscreen(ctx, fullWas)
        if (dev.asfakul.yumeiro.sources.hub.YumeiroHub.enabled.value != hubWasOn) dev.asfakul.yumeiro.sources.hub.YumeiroHub.setEnabled(ctx, hubWasOn)
        OtherSources.setMode(ctx, OtherSources.defaultMode(DeviceClass.lowEnd))
        runCatching { server.close() }
    }

    private fun serve(s: Socket) = runCatching {
        s.use {
            val reader = s.getInputStream().bufferedReader()
            val lines = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
            val first = lines.firstOrNull() ?: return@use
            if (!first.startsWith("GET")) return@use
            val out = s.getOutputStream()
            if ("/banner.png" in first) {
                val ref = lines.firstOrNull { it.startsWith("Referer:", true) }?.substringAfter(":")?.trim().orEmpty()
                artHits += ref
                out.write("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: ${banner.size}\r\nConnection: close\r\n\r\n".toByteArray())
                out.write(banner); out.flush(); return@use
            }
            val range = lines.firstOrNull { it.startsWith("Range:", true) }?.substringAfter("=")?.substringBefore("-")?.trim()?.toLongOrNull()
            val from = (range ?: 0L).toInt().coerceIn(0, clip.size)
            val status = if (range != null) "206 Partial Content" else "200 OK"
            val head = buildString {
                append("HTTP/1.1 $status\r\nContent-Type: video/mp4\r\nAccept-Ranges: bytes\r\n")
                append("Content-Length: ${clip.size - from}\r\n")
                if (range != null) append("Content-Range: bytes $from-${clip.size - 1}/${clip.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(head.toByteArray()); out.write(clip, from, clip.size - from); out.flush()
        }
    }

    private fun has(t: String) = runCatching { rule.onAllNodesWithTag(t, true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
    private fun count(t: String) = runCatching { rule.onAllNodesWithTag(t, true).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun bounds(t: String): Rect? = runCatching { rule.onAllNodesWithTag(t, true).fetchSemanticsNodes().first().boundsInRoot }.getOrNull()
    private fun settle(ms: Long = 600) { Thread.sleep(ms); runCatching { rule.waitForIdle() } }
    private fun wait(what: String, ms: Long, cond: () -> Boolean) {
        val end = android.os.SystemClock.uptimeMillis() + ms
        var ok = false
        while (android.os.SystemClock.uptimeMillis() < end) {
            if (runCatching { cond() }.getOrDefault(false)) { ok = true; break }
            // Let Compose draw (a plain sleep runs no frames in a compose test: the player only appeared after the timeout).
            runCatching { rule.waitForIdle() }
            Thread.sleep(500)
        }
        if (!ok) FirstRun.shot("r50_seek_${what.replace(' ', '_')}")
        assertTrue("$what (after $ms ms) · phase=${OnlineSession.state.value?.phase} playback=${PlaybackDiagnostics.state.value} · ${FirstRun.onScreen(rule)}", ok)
    }
    private fun statusBarShown(): Boolean {
        var shown = false
        rule.runOnUiThread {
            val insets = ViewCompat.getRootWindowInsets(rule.activity.window.decorView)
            shown = insets?.isVisible(WindowInsetsCompat.Type.statusBars()) ?: false
        }
        return shown
    }
    private fun pause() = rule.runOnUiThread { PlaybackSession.playerForTest?.pause() }
    private fun showControls() {
        repeat(4) {
            if (has("video_seekbar") && (has("video_action_tray") || !has("video_fullscreen_on"))) return
            if (Edition.isTv) inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER)
            else runCatching { rule.onAllNodesWithTag("video_player_root", true)[0].performClick() }
            settle(900)
        }
    }

    private var stepWas = VideoPrefs.SEEK_STEP_DEFAULT
    private var quickWas = dev.asfakul.yumeiro.online.OnlineSettings.QUICK_SKIP_DEFAULT

    private fun detail(): OnlineDetail {
        val base = "http://127.0.0.1:${server.localPort}"
        val api = SubDub(base)
        SourceHub.publishVideo(BRIDGE, SourceHub.Ecosystem.CLOUDSTREAM, listOf(api))
        OnlineRepository.clearCaches()
        return runBlocking { OnlineRepository.load(api, "$base/title/r50") }
    }
    private fun position(): Long { var p = 0L; rule.runOnUiThread { p = PlaybackSession.playerForTest?.currentPosition ?: 0L }; return p }
    private fun duration(): Long { var p = 0L; rule.runOnUiThread { p = PlaybackSession.playerForTest?.duration?.takeIf { it > 0 } ?: 0L }; return p }

    private fun typeCustom(tag: String, value: String) {
        rule.onAllNodesWithTag("${tag}_custom", true)[0].performScrollTo().performClick()
        settle()
        // The chip can sit past the right edge of its sideways-scrolling row; then the tap lands beside it.
        if (!has("${tag}_field")) {
            rule.onAllNodesWithTag("${tag}_custom", true)[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            settle()
        }
        wait("${tag} field", 5_000) { has("${tag}_field") }
        rule.onAllNodesWithTag("${tag}_field", true)[0].performTextInput(value)
        settle(300)
        rule.onAllNodesWithTag("${tag}_set", true)[0].performClick()
        settle()
    }

    @Test fun a_settingsKeepACustomLength() {
        stepWas = VideoPrefs.seekStepSec.value
        quickWas = dev.asfakul.yumeiro.online.OnlineSettings.quickSkipSec.value
        try {
            // A fresh preference reads 10 s (the default stays what it was).
            assertEquals(10, VideoPrefs.SEEK_STEP_DEFAULT)
            rule.runOnUiThread {
                rule.activity.setContent {
                    dev.asfakul.yumeiro.ui.theme.MTPlayerTheme {
                        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            dev.asfakul.yumeiro.ui.screens.settings.PlayerControlsCard()
                            dev.asfakul.yumeiro.ui.screens.settings.OnlineSettingsCard(dev.asfakul.yumeiro.ui.screens.settings.OnlinePart.SKIP)
                        }
                    }
                }
            }
            wait("seek step row", 20_000) { has("qa_seek_step") }
            typeCustom("qa_seek_step", "42")
            log("seek step ${VideoPrefs.seekStepSec.value}")
            assertEquals("custom seek step kept", 42, VideoPrefs.seekStepSec.value)
            assertTrue("42 is shown selected", has("qa_seek_step_42"))
            typeCustom("qa_seek_step", "3")
            assertEquals("a step under 5 s is refused", 42, VideoPrefs.seekStepSec.value)
            rule.onAllNodesWithTag("qa_seek_step_custom", true)[0].performClick(); settle()
            typeCustom("qa_seek_step", "37")
            assertEquals("any whole seconds", 37, VideoPrefs.seekStepSec.value)
            assertTrue("the custom length shows as its own chip", has("qa_seek_step_current"))
            FirstRun.shot("r50_seek_a_settings")
            wait("quick skip row", 20_000) { has("setting_quick_skip") }
            typeCustom("setting_quick_skip", "77")
            assertEquals("custom quick skip kept", 77, dev.asfakul.yumeiro.online.OnlineSettings.quickSkipSec.value)
            log("R50SEEK_RESULT_A PASS")
        } finally {
            VideoPrefs.setSeekStep(ctx, stepWas)
            dev.asfakul.yumeiro.online.OnlineSettings.setQuickSkip(ctx, quickWas)
        }
    }

    @Test fun b_playerJumpsByTheStep() {
        stepWas = VideoPrefs.seekStepSec.value
        try {
            val d = detail()
            rule.runOnUiThread { OnlineSession.play(ctx, d, version = d.versions.first(), episodeIndex = 0, resumeMs = 0L) }
            wait("first frame", 60_000) { PlaybackDiagnostics.state.value.firstFrame && duration() > 0 }
            val len = duration()
            // 7 s: not one of the chips and clearly not the old 10 s (the test clip is 12 s long).
            val step = 7
            log("clip $len ms → step $step s")
            assertTrue("the clip is long enough to test a jump: $len", len >= 10_000)
            VideoPrefs.setSeekStep(ctx, step)
            wait("player shown", 20_000) { has("video_player_root") }
            pause(); settle(800)
            rule.runOnUiThread { PlaybackSession.playerForTest?.seekTo(1_000L) }
            settle(1_200)
            val before = position()
            // Double tap on the right side (the gesture layer is the same on phone and TV).
            rule.onAllNodesWithTag("video_player_root", true)[0].performTouchInput {
                doubleClick(androidx.compose.ui.geometry.Offset(width * 0.85f, height * 0.5f))
            }
            wait("jumped", 15_000) { position() >= before + step * 1_000L - 1_500 }
            val after = position()
            log("before=$before after=$after step=$step")
            assertTrue("jumped by the step, not 10 s: ${after - before}", after - before in (step * 1_000L - 1_500)..(step * 1_000L + 1_500))
            val feedback = runCatching { rule.onAllNodesWithText("+${step}s", true, true).fetchSemanticsNodes().size }.getOrDefault(0)
            log("feedback nodes $feedback")
            FirstRun.shot("r50_seek_b_jump")
            log("R50SEEK_RESULT_B PASS")
        } finally { VideoPrefs.setSeekStep(ctx, stepWas) }
    }

    private companion object { const val BRIDGE = "yu-r50-seek" }
}
