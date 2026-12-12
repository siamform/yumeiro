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
import androidx.compose.ui.test.performScrollToNode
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
 * r50 item 40 (owner: "Continue plays at the saved spot; Dub by default; resume on every stream page") on a device,
 * with a local Sub / Dub extension (no live site, so it never skips):
 *  a) Default audio Dub: a title opened without a pick plays its Dub version;
 *  b) Continue watching plays the saved episode in the player at the saved spot (not from 0, no title page);
 *  c) watched on another source: the title page's "Resume here" plays that episode here at the saved spot.
 * Log tag YuR50Resume; R50RESUME_RESULT_<x> PASS.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50ResumeDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun log(s: String) = Log.i("YuR50Resume", s)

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
        clip = inst.context.assets.open("seek_plain60.mp4") /* 60 s: the saved spot (30 s) is past the app's 15 s resume floor, so a start from 0 cannot reach it in the wait */.use { it.readBytes() }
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
    private fun closePlayer() {
        repeat(4) {
            if (!has("video_player_root") && !has("floating_close")) return
            if (has("floating_close")) runCatching { rule.onAllNodesWithTag("floating_close", true)[0].performClick() }
            else rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            settle(1_000)
        }
        wait("player closed", 10_000) { !has("video_player_root") && !has("floating_close") }
    }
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
        if (!ok) FirstRun.shot("r50_resume_${what.replace(' ', '_')}")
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

    private var audioWas = VideoPrefs.AudioDefault.SUB

    private fun detail(): Pair<MainAPI, OnlineDetail> {
        val base = "http://127.0.0.1:${server.localPort}"
        val api = SubDub(base)
        SourceHub.publishVideo(BRIDGE, SourceHub.Ecosystem.CLOUDSTREAM, listOf(api))
        OnlineRepository.clearCaches()
        return api to runBlocking { OnlineRepository.load(api, "$base/title/r50") }
    }
    private fun position(): Long { var p = 0L; rule.runOnUiThread { p = PlaybackSession.playerForTest?.currentPosition ?: 0L }; return p }
    private fun duration(): Long { var p = 0L; rule.runOnUiThread { p = PlaybackSession.playerForTest?.duration?.takeIf { it > 0 } ?: 0L }; return p }
    private fun stop() { runCatching { rule.runOnUiThread { OnlineSession.end(); PlaybackSession.releaseNow() } }; settle(800) }

    /** Plays once to learn the clip's length; a spot in its middle (well past the start). */
    /** Each test serves the title on a new port; the app matches its history across hosts, so clear every copy. */
    private fun clearTitle(d: OnlineDetail) {
        repeat(20) { OnlineHistory.entry(d.api, d.url)?.let { OnlineHistory.remove(ctx, it.api, it.url) } ?: return }
    }

    private fun spot(d: OnlineDetail): Long {
        rule.runOnUiThread { OnlineSession.play(ctx, d, version = d.versions.first(), episodeIndex = 0, resumeMs = 0L) }
        wait("length known", 60_000) { PlaybackDiagnostics.state.value.firstFrame && duration() > 0 }
        val len = duration(); stop(); PlaybackDiagnostics.reset("")
        log("clip length $len ms")
        assertTrue("the clip is long enough to resume inside it: $len", len >= 6_000)
        return len / 2
    }

    @Test fun a_dubByDefault() {
        audioWas = VideoPrefs.audio.value
        VideoPrefs.setAudio(ctx, VideoPrefs.AudioDefault.DUB)
        try {
            val (_, d) = detail()
            rule.runOnUiThread { OnlineSession.play(ctx, d) }
            wait("first frame", 60_000) { PlaybackDiagnostics.state.value.firstFrame }
            val s = OnlineSession.state.value!!
            log("default version=${s.version} link=${s.link?.url}")
            assertTrue("Dub plays first: ${s.version}", s.version.contains("Dub", true))
            assertTrue("a Dub link plays: ${s.link?.url}", s.link?.url?.contains("/dub") == true)
            log("R50RESUME_RESULT_A PASS")
        } finally { VideoPrefs.setAudio(ctx, audioWas) }
    }

    @Test fun b_continuePlaysAtTheSavedSpot() {
        val (_, d) = detail()
        val at = spot(d)
        val dub = d.versions.first { it.contains("Dub", true) }
        val eps = OnlineSession.episodesOf(d, dub)
        OnlineHistory.ensureLoaded(ctx)
        clearTitle(d)
        OnlineHistory.record(ctx, d, dub, eps[1], at, duration().takeIf { it > 0 } ?: (at * 2))
        val entry = OnlineHistory.entry(d.api, d.url)!!
        var titlePage = false
        rule.runOnUiThread { OnlineSession.resume(ctx, entry) { titlePage = true } }
        wait("player opened", 60_000) { titlePage || PlaybackDiagnostics.state.value.firstFrame }
        assertTrue("Continue opened the title page", !titlePage)
        val s = OnlineSession.state.value!!
        assertEquals("the saved version", dub, s.version)
        assertEquals("the saved episode", eps[1].data, s.episodes.getOrNull(s.index)?.data)
        wait("at the saved spot", 20_000) { position() >= at - 1_500 }
        log("resumed at ${position()} want $at")
        log("R50RESUME_RESULT_B PASS")
    }

    @Test fun c_resumeHereFromAnotherSourceAtTheSpot() {
        val (_, d) = detail()
        val at = spot(d)
        val dub = d.versions.first { it.contains("Dub", true) }
        val eps = OnlineSession.episodesOf(d, dub)
        OnlineHistory.ensureLoaded(ctx)
        clearTitle(d)
        val other = d.copy(api = "R50 Other Source", url = d.url + "#r50-other")
        OnlineHistory.record(ctx, other, dub, eps[1], at, at * 2)
        // The probe's player is still on screen (v49p 48937081995: it covered the page, so the tap on "Resume here"
        // landed on the player). Close it the way a person does: Back to the floating player, then its close button.
        closePlayer()
        // The title page inside the real app (its player host is part of the app's scaffold; a bare
        // setContent with the page alone has no player, so a tap went to PLAYING and nothing played: p1b 48933471206).
        wait("app open", 30_000) { com.lagradost.cloudstream3.utils.AppContextUtils.opener != null }
        rule.runOnUiThread { com.lagradost.cloudstream3.utils.AppContextUtils.opener?.invoke(d.url, d.api, "") }
        wait("title page", 30_000) { has("online_detail_list") }
        runCatching { rule.onAllNodesWithTag("online_detail_list", true)[0].performScrollToNode(androidx.compose.ui.test.hasTestTag("online_detail_resume_here")) }
        settle(800)
        wait("Resume here", 20_000) { has("online_detail_resume_here") }
        FirstRun.shot("r50_resume_c_last_activity")
        rule.onAllNodesWithTag("online_detail_resume_here", true)[0].performClick()
        wait("playing here", 60_000) { PlaybackDiagnostics.state.value.firstFrame && OnlineSession.state.value?.api == d.api }
        val s = OnlineSession.state.value!!
        assertEquals("the same episode", eps[1].data, s.episodes.getOrNull(s.index)?.data)
        wait("at the saved spot", 20_000) { position() >= at - 1_500 }
        log("resume here at ${position()} want $at")
        log("R50RESUME_RESULT_C PASS")
        OnlineHistory.remove(ctx, other.api, other.url)
    }

    private companion object { const val BRIDGE = "yu-r50-resume" }
}
