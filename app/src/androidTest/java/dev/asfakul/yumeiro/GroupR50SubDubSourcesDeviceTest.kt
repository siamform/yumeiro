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
 * r50 item 11 on a device: a Sub / Dub title plus a second site with the same title and no Sub / Dub; while Dub
 * plays, that site's source is not labelled Dub. Log tag YuR50SubDub; R50SUBDUB_RESULT PASS. Shots r50_subdub_*.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50SubDubSourcesDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun log(s: String) = Log.i("YuR50SubDub", s)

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
        if (!ok) FirstRun.shot("r50_subdub_${what.replace(' ', '_')}")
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

    private fun open() {
        val base = "http://127.0.0.1:${server.localPort}"
        val api = SubDub(base)
        SourceHub.publishVideo(BRIDGE, SourceHub.Ecosystem.CLOUDSTREAM, listOf(api))
        OnlineRepository.clearCaches()
        val detail = runBlocking { OnlineRepository.load(api, "$base/title/r50") }
        log("versions=${detail.versions} banner=${detail.backgroundUrl}")
        assertTrue("the fake title has Sub and Dub: ${detail.versions}", detail.versions.size >= 2)
        rule.runOnUiThread { OnlineSession.play(ctx, detail, episodeIndex = 0) }
        wait("first frame", 60_000) { PlaybackDiagnostics.state.value.firstFrame }
        // The watch page may open docked; then the full-screen button takes it to full screen, as a person would.
        val end = android.os.SystemClock.uptimeMillis() + 8_000
        while (!Edition.isTv && !has("video_fullscreen_on") && android.os.SystemClock.uptimeMillis() < end) settle(500)
        if (!Edition.isTv && !has("video_fullscreen_on")) {
            showControls()
            runCatching { rule.onAllNodesWithTag("video_fullscreen_btn", true)[0].performClick() }
            settle(1_500)
        }
        wait("opened full screen", 15_000) { has("video_fullscreen_on") || Edition.isTv }
        pause()
        showControls()
        wait("controls with the row", 10_000) { has("video_seekbar") && has("video_action_tray") }
    }

    /** A site without Sub / Dub (one unnamed version) that has the same title. */
    private class Plain(base: String) : MainAPI() {
        override var name = "YuR50 Plain"
        override var mainUrl = base
        override val supportedTypes = setOf(TvType.Anime, TvType.TvSeries)
        override suspend fun search(query: String): List<SearchResponse> = listOf(newTvSeriesSearchResponse("R50 player", "$mainUrl/plain/r50", TvType.TvSeries))
        override suspend fun load(url: String): LoadResponse = newTvSeriesLoadResponse("R50 player", url, TvType.TvSeries,
            (1..2).map { e -> newEpisode("$mainUrl/v/plain$e", { episode = e; season = 1 }, false) })
        override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
            callback(newExtractorLink("PlainSrv", "PlainSrv", "$data/clip.mp4") { quality = Qualities.P1080.value })
            return true
        }
    }

    /**
     * r50 item 11 (owner: "in source, sub and dub show the same source"): while Dub plays, a source from a site
     * without Sub / Dub must not be listed as Dub (before: it was labelled with the playing version, so the same
     * source showed as Sub under Sub and as Dub under Dub). Its group is "More sources"; the title's own Dub links
     * stay under Dub.
     */
    @Test fun a_otherSiteSourceIsNotLabelledDub() {
        val base = "http://127.0.0.1:${server.localPort}"
        val api = SubDub(base)
        OtherSources.setMode(ctx, OtherSources.Mode.PARALLEL)
        SourceHub.publishVideo(BRIDGE, SourceHub.Ecosystem.CLOUDSTREAM, listOf(api, Plain(base)))
        OnlineRepository.clearCaches()
        val detail = runBlocking { OnlineRepository.load(api, "$base/title/r50") }
        val dub = detail.versions.first { it.contains("Dub", true) }
        rule.runOnUiThread { OnlineSession.play(ctx, detail, version = dub, episodeIndex = 0) }
        wait("the other site's source joined", 60_000) { OnlineSession.state.value?.links?.any { it.via == "YuR50 Plain" } == true }
        val s = OnlineSession.state.value!!
        assertEquals(dub, s.version)
        val plain = s.links.first { it.via == "YuR50 Plain" }
        val own = s.links.first { it.via == null && it.name == "Main" }
        log("plain unknown=${plain.audioUnknown} audio=${AudioLanguages.ofLink(plain, dub)} own=${AudioLanguages.ofLink(own, dub)}")
        assertTrue("the other site's source is not tied to Dub", plain.audioUnknown)
        assertEquals("own Dub link stays Dub", AudioLanguages.Kind.DUB, AudioLanguages.ofLink(own, dub).kind)
        assertEquals("the other site's link is not called Dub", null, AudioLanguages.ofLink(plain, dub).kind)
        // On screen: the Sources panel splits them; the other site's source sits under More sources.
        wait("first frame", 60_000) { PlaybackDiagnostics.state.value.firstFrame }
        pause()
        val end = android.os.SystemClock.uptimeMillis() + 8_000
        while (!Edition.isTv && !has("video_fullscreen_on") && android.os.SystemClock.uptimeMillis() < end) settle(500)
        showControls()
        wait("Sources button", 15_000) { has("online_player_sources") }
        runCatching { rule.onAllNodesWithTag("online_player_sources", true)[0].performClick() }
        settle(1_200)
        wait("two source groups", 15_000) { count("online_player_source_group") >= 2 }
        val more = runCatching { rule.onAllNodesWithText("More sources", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
        FirstRun.shot("r50_subdub_a_sources")
        assertTrue("More sources group · ${FirstRun.onScreen(rule)}", more)
        log("R50SUBDUB_RESULT PASS")
    }

    private companion object { const val BRIDGE = "yu-r50-subdub" }
}
