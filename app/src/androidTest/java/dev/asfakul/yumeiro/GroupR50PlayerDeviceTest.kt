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
 * r50 owner items 6, 7, 8, 9, 10, 13 on a real emulator, in the stream player at full screen:
 * - 8: no separate CC button; one Subtitles button; Sources names the Sub / Dub it plays.
 * - 7: Subtitles, Sources and Sub / Dub sit in the row under the seek bar.
 * - 10: no Next in that row.
 * - 6 / 13: after a dialog opens and closes, the status bar stays hidden (immersive full screen).
 * - 9: the next-episode card shows artwork (the show's banner, fetched with the source's image headers).
 * A fake CloudStream source: one anime, two episodes, Sub and Dub, served by a local HTTP server. Log tag YuR50Player.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50PlayerDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun log(s: String) = Log.i("YuR50Player", s)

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
        if (!ok) FirstRun.shot("r50_player_${what.replace(' ', '_')}")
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

    @Test fun a_oneSubtitlesButtonAndSourcesUnderTheSeekBar() {
        open()
        FirstRun.shot("r50_player_row")
        val seek = bounds("video_seekbar")!!
        val tray = bounds("video_action_tray")!!
        log("seek=$seek tray=$tray cc=${count("video_cc_btn")} subs=${count("video_subtitle_btn")} next=${count("online_player_next")}")
        assertEquals("no separate CC button (item 8)", 0, count("video_cc_btn"))
        assertEquals("exactly one Subtitles button (item 8)", 1, count("video_subtitle_btn"))
        val subs = bounds("video_subtitle_btn")!!
        assertTrue("Subtitles sits in the row under the seek bar (item 7): subs=$subs seek=$seek", subs.top >= seek.top && subs.top >= tray.top - 1f)
        assertTrue("Sources is in the row (item 7)", has("online_player_sources"))
        val src = bounds("online_player_sources")!!
        assertTrue("Sources sits under the seek bar: src=$src seek=$seek", src.top >= seek.top)
        val version = OnlineSession.state.value?.version.orEmpty()
        val srcSem = rule.onAllNodesWithTag("online_player_sources", true).fetchSemanticsNodes().first().config.toString()
        log("version=$version sources=$srcSem")
        assertTrue("Sources names the Sub / Dub it plays (item 8): '$version' in $srcSem", version.isNotBlank() && version in srcSem)
        assertTrue("Sub / Dub switch is in the row (item 7)", has("online_player_version"))
        assertTrue("Sub / Dub switch sits under the seek bar", bounds("online_player_version")!!.top >= seek.top)
        assertEquals("no Next in the full-screen row (item 10)", 0, count("online_player_next"))
        log("R50_PLAYER_A_RESULT PASS")
    }

    @Test fun b_statusBarStaysHiddenAfterADialog() {
        open()
        if (!Edition.isTv) assertTrue("full screen hides the status bar (item 13)", !statusBarShown())
        rule.onAllNodesWithTag("video_subtitle_btn", true)[0].performClick()
        settle(1_500)
        FirstRun.shot("r50_player_dialog")
        inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        settle(2_500)
        FirstRun.shot("r50_player_after_dialog")
        wait("still in full screen after the dialog", 5_000) { has("video_fullscreen_on") || Edition.isTv }
        val shown = statusBarShown()
        log("status bar shown after dialog = $shown")
        assertTrue("the status bar stays hidden after a dialog closes (items 6/13)", !shown)
        log("R50_PLAYER_B_RESULT PASS")
    }

    @Test fun c_upNextCardShowsTheBanner() {
        open()
        // The player may load the banner once (media session / notification art) before the card shows; Coil then
        // serves the card from its memory cache, so count every banner request since the title opened.
        log("art requests at open=$artHits")
        rule.runOnUiThread {
            val p = PlaybackSession.playerForTest!!
            p.seekTo((p.duration - 400L).coerceAtLeast(0L)); p.play()
        }
        wait("up-next card", 20_000) { has("video_up_next_card") }
        FirstRun.shot("r50_player_up_next")
        assertTrue("the up-next card has artwork (item 9)", has("video_up_next_art"))
        wait("the banner was fetched with the source's Referer (requests=$artHits)", 10_000) { artHits.any { "yu-r50" in it } }
        log("art requests=$artHits R50_PLAYER_C_RESULT PASS")
    }

    private companion object { const val BRIDGE = "yu-r50-player" }
}
