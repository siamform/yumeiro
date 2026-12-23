/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
@file:OptIn(com.lagradost.cloudstream3.Prerelease::class)

package dev.asfakul.yumeiro

import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.utils.CLEARKEY_DRM_UUID
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newDrmExtractorLink
import dev.asfakul.yumeiro.online.OnlineRepository
import dev.asfakul.yumeiro.online.OnlineSession
import dev.asfakul.yumeiro.online.OtherSources
import dev.asfakul.yumeiro.online.StreamPrefs
import dev.asfakul.yumeiro.player.PlaybackDiagnostics
import dev.asfakul.yumeiro.player.PlaybackSession
import dev.asfakul.yumeiro.sources.SourceHub
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * 22-Dec item 30: Settings → Streaming → Starting a video → "Let me pick". The real watch page lists the sources and
 * plays nothing until one is tapped; the tapped one then plays to a first frame in the real player. Generated test
 * clip (the ClearKey test pattern used by DrmLinksDeviceTest), served from the device. Log tag R71_STREAM.
 */
@RunWith(AndroidJUnit4::class)
class R71StreamingDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private lateinit var files: Map<String, ByteArray>
    private lateinit var server: ServerSocket
    @Volatile private var running = true
    private var hubWasOn = true

    private class TwoServers(base: String) : MainAPI() {
        override var name = "YuR71 TwoServers"
        override var mainUrl = base
        override val supportedTypes = setOf(TvType.Movie)
        override suspend fun load(url: String): LoadResponse = newMovieLoadResponse("R71 pick", url, TvType.Movie, url)
        override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
            listOf("Alpha" to Qualities.P1080.value, "Beta" to Qualities.P240.value).forEach { (n, q) ->
                callback(newDrmExtractorLink("TwoServers", "$n server", "$mainUrl/ck/$n/manifest.mpd", ExtractorLinkType.DASH, CLEARKEY_DRM_UUID) {
                    quality = q; kid = "p-YcNz4hkDPCEJH6YHvzuA"; key = "dqbGXF6nYgRr10mi5jLMuw"; kty = "oct"
                })
            }
            return true
        }
    }

    @Before fun setUp() {
        dev.asfakul.yumeiro.online.OnlineRuntime.init(ctx)
        dev.asfakul.yumeiro.cache.DataCache.init(ctx)
        files = listOf("manifest.mpd", "v.mp4", "a.mp4").associateWith { f -> inst.context.assets.open("ck_clearkey/$f").use { it.readBytes() } }
        server = ServerSocket(0)
        thread(isDaemon = true, name = "r71-stream-server") {
            while (running) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { serve(s) }
            }
        }
        rule.runOnUiThread { PlaybackSession.releaseNow() }
        StreamPrefs.init(ctx); StreamPrefs.setPick(ctx, StreamPrefs.Pick.ASK)
        OtherSources.init(ctx); OtherSources.setMode(ctx, OtherSources.Mode.OFF)
        hubWasOn = dev.asfakul.yumeiro.sources.hub.YumeiroHub.enabled.value
        if (hubWasOn) dev.asfakul.yumeiro.sources.hub.YumeiroHub.setEnabled(ctx, false)
        FirstRun.toTabs(rule)
        FirstRun.dismissPrompts(rule)
        PlaybackDiagnostics.reset("")
    }

    @After fun tearDown() {
        running = false
        runCatching { rule.runOnUiThread { OnlineSession.end(); PlaybackSession.releaseNow() } }
        StreamPrefs.setPick(ctx, StreamPrefs.Pick.BEST)
        SourceHub.remove(BRIDGE)
        if (dev.asfakul.yumeiro.sources.hub.YumeiroHub.enabled.value != hubWasOn) dev.asfakul.yumeiro.sources.hub.YumeiroHub.setEnabled(ctx, hubWasOn)
        OtherSources.setMode(ctx, OtherSources.defaultMode(DeviceClass.lowEnd))
        runCatching { server.close() }
    }

    private fun serve(s: Socket) = runCatching {
        s.use {
            val reader = s.getInputStream().bufferedReader()
            val lines = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
            val first = lines.firstOrNull() ?: return@use
            val path = first.split(' ').getOrNull(1).orEmpty().substringBefore('?')
            val out = s.getOutputStream()
            val body = files[path.substringAfterLast('/')]?.takeIf { path.startsWith("/ck/") }
            if (body == null) {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()); out.flush(); return@use
            }
            val type = if (path.endsWith(".mpd")) "application/dash+xml" else "video/mp4"
            val spec = lines.firstOrNull { it.startsWith("Range:", true) }?.substringAfter("=")?.trim()
            val from = spec?.substringBefore('-')?.toLongOrNull()?.toInt()?.coerceIn(0, body.size) ?: 0
            val to = spec?.substringAfter('-', "")?.toLongOrNull()?.toInt()?.coerceIn(from, body.size - 1) ?: (body.size - 1)
            val len = to - from + 1
            val head = buildString {
                append(if (spec != null) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                append("Content-Type: $type\r\nAccept-Ranges: bytes\r\nContent-Length: $len\r\n")
                if (spec != null) append("Content-Range: bytes $from-$to/${body.size}\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(head.toByteArray())
            if (!first.startsWith("HEAD")) out.write(body, from, len)
            out.flush()
        }
    }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val ok = runCatching { rule.waitUntil(ms) { runCatching { cond() }.getOrDefault(false) }; true }.getOrDefault(false)
        if (!ok) FirstRun.shot("r71_stream_${what.replace(' ', '_')}")
        assertTrue("$what (after $ms ms) · state=${OnlineSession.state.value?.let { "${it.phase} picking=${it.picking} links=${it.links.size} msg=${it.message}" }} playback=${PlaybackDiagnostics.state.value}", ok)
    }

    @Test fun letMePickWaitsForATap() {
        val base = "http://127.0.0.1:${server.localPort}"
        val api = TwoServers(base)
        SourceHub.publishVideo(BRIDGE, SourceHub.Ecosystem.CLOUDSTREAM, listOf(api))
        OnlineRepository.clearCaches()
        val detail = runBlocking { OnlineRepository.load(api, "$base/title/pick") }
        rule.runOnUiThread { OnlineSession.play(ctx, detail) }

        waitFor("sources listed", 60_000) { OnlineSession.state.value?.let { it.picking && it.linksDone && it.links.size == 2 } == true }
        waitFor("pick prompt on screen", 15_000) { rule.onAllNodesWithTag("online_pick_source", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        assertFalse("nothing plays before a pick: ${PlaybackDiagnostics.state.value}", PlaybackDiagnostics.state.value.firstFrame)
        assertEquals(OnlineSession.Phase.RESOLVING, OnlineSession.state.value?.phase)
        FirstRun.shot("r71_stream_pick_list")
        Log.i("R71_STREAM", "LIST PASS ${OnlineSession.state.value?.links?.map { it.name }}")

        val second = OnlineSession.state.value!!.links[1].name
        tapSource(second)
        waitFor("first frame", 60_000) { PlaybackDiagnostics.state.value.firstFrame }
        val st = OnlineSession.state.value!!
        assertFalse(st.picking)
        assertEquals("the tapped source plays", second, st.link?.name)
        FirstRun.shot("r71_stream_picked_playing")
        Log.i("R71_STREAM", "RESULT_PICK PASS ${st.link?.name}")
    }

    /** Full player: the prompt's own list. Phone watch page: the source rows under the player (opened if folded). */
    private fun tapSource(name: String) {
        val items = rule.onAllNodesWithTag("online_pick_source_item", useUnmergedTree = true)
        if (items.fetchSemanticsNodes().size >= 2) { items[1].performClick(); return }
        val rows = { rule.onAllNodesWithText(name, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        if (!rows()) rule.onAllNodesWithTag("watch_server_group_header", useUnmergedTree = true).fetchSemanticsNodes().indices.forEach {
            runCatching { rule.onAllNodesWithTag("watch_server_group_header", useUnmergedTree = true)[it].performScrollTo().performClick() }
        }
        waitFor("source row $name", 10_000, rows)
        val row = rule.onAllNodesWithText(name, substring = true, useUnmergedTree = true)[0]
        runCatching { row.performScrollTo() }
        row.performClick()
    }

    private companion object { const val BRIDGE = "yu-r71-stream" }
}
