/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.music.server.MusicServer
import dev.asfakul.yumeiro.player.AudioQuality
import dev.asfakul.yumeiro.ui.viewmodel.MainViewModel
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * r50 item 41 (owner: "lossless music streaming in the Audio section, for IEMs / hi-fi") in the real app on a phone.
 * A local Subsonic-compatible server (token auth checked exactly as Navidrome does: t = md5(password + s)) holds one
 * album with a real 24-bit / 96 kHz FLAC. Music → source sheet → "Music server · Lossless" → a wrong password is
 * refused on screen → the right one connects → the album and the song's "FLAC · 24-bit / 96 kHz" badge show → tap
 * plays it: the server is asked for the ORIGINAL file (format=raw, no maxBitRate) and the music player decodes FLAC at
 * 96 kHz (lossless). The queue keeps only yusub:<id> (no token), and the saved password is sealed (not in the file).
 * Log tag YuR50Lossless; R50LOSSLESS_RESULT PASS.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class GroupR50LosslessMusicDeviceTest {
    @get:Rule(order = 0) val hang = HangDumpRule()
    @get:Rule(order = 1) val perms = StartupPermissionsRule()
    @get:Rule(order = 2) val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private fun log(s: String) = Log.i("YuR50Lossless", s)
    private fun count(tag: String) = runCatching { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun has(tag: String) = count(tag) > 0
    private fun hasText(t: String) = runCatching { rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
    private fun settle(ms: Long = 700) { runCatching { rule.waitForIdle() }; SystemClock.sleep(ms); runCatching { rule.waitForIdle() } }
    private fun tap(tag: String) { FirstRun.tapVisible(rule, tag); settle() }
    private fun type(tag: String, text: String) { rule.onAllNodesWithTag(tag, true)[0].performTextReplacement(text); settle(300) }
    private fun wait(what: String, ms: Long = 20_000, ok: () -> Boolean) {
        val done = runCatching { rule.waitUntil(ms) { runCatching(ok).getOrDefault(false) }; true }.getOrDefault(false)
        if (!done) FirstRun.shot("r50_lossless_fail_" + what.filter { it.isLetterOrDigit() }.take(30))
        assertTrue("$what (after ${ms}ms) · codec=${vm().playbackState.value.audioCodec} · ${FirstRun.onScreen(rule)}", done)
    }
    private fun vm() = ViewModelProvider(rule.activity)[MainViewModel::class.java]

    private lateinit var server: MockWebServer
    private val seen = CopyOnWriteArrayList<String>()
    private lateinit var flac: ByteArray
    private var wifiWas = AudioQuality.Tier.HIRES_MAX
    private var mobileWas = AudioQuality.Tier.YOUTUBE

    private val album = """{"id":"al-1","name":"Hi-Res Test Album","artist":"Yu Quartet","coverArt":"al-1","songCount":1,"year":2026}"""
    private val song = """{"id":"tr-1","title":"Sine in A","artist":"Yu Quartet","album":"Hi-Res Test Album","duration":6,"coverArt":"al-1","suffix":"flac","contentType":"audio/flac","bitRate":2300,"size":516424,"bitDepth":24,"samplingRate":96000}"""

    private fun ok(body: String) = MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
        .body("""{"subsonic-response":{"status":"ok","version":"1.16.1"$body}}""").build()

    @Before fun setUp() {
        flac = inst.context.assets.open("r50_hires_24_96.flac").use { it.readBytes() }
        MusicServer.disconnect(ctx)
        // The emulator's network may count as metered: use a lossless tier for both so "original file" is what applies.
        AudioQuality.init(ctx); wifiWas = AudioQuality.wifi.value; mobileWas = AudioQuality.mobile.value
        AudioQuality.setWifi(ctx, AudioQuality.Tier.HIRES_MAX); AudioQuality.setMobile(ctx, AudioQuality.Tier.HIRES_MAX)
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val u = request.url
                val method = u.encodedPath.substringAfterLast('/').removeSuffix(".view")
                seen += method + "?" + (u.encodedQuery ?: "")
                val user = u.queryParameter("u"); val t = u.queryParameter("t"); val s = u.queryParameter("s")
                if (user != USER || s.isNullOrBlank() || t != MusicServer.token(PASSWORD, s))
                    return MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                        .body("""{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":40,"message":"Wrong username or password"}}}""").build()
                return when (method) {
                    "ping" -> ok("")
                    "getAlbumList2" -> ok(""","albumList2":{"album":[$album]}""")
                    "search3" -> ok(""","searchResult3":{"album":[$album],"song":[$song]}""")
                    "getAlbum" -> ok(""","album":${album.dropLast(1)},"song":[$song]}""")
                    "getCoverArt" -> MockResponse.Builder().code(404).build()
                    "stream" -> MockResponse.Builder().code(200).addHeader("Content-Type", "audio/flac").body(Buffer().write(flac)).build()
                    else -> MockResponse.Builder().code(404).build()
                }
            }
        }
        server.start()
        FirstRun.toTabs(rule)
        FirstRun.dismissPrompts(rule)
    }

    @After fun tearDown() {
        runCatching { rule.runOnUiThread { vm().stopPlayback() } }
        AudioQuality.setWifi(ctx, wifiWas); AudioQuality.setMobile(ctx, mobileWas)
        MusicServer.disconnect(ctx)
        runCatching { server.close() }
    }

    @Test fun a_connectsAndPlaysTheOriginalFlac() {
        org.junit.Assume.assumeFalse("the Music source sheet is a phone header action", Edition.isTv)
        tap("nav_tab_music")
        wait("Music source action") { has("music_source_action") }
        tap("music_source_action")
        wait("source sheet offers the music server") { has("music_source_server") }
        FirstRun.shot("r50_lossless_sheet")
        tap("music_source_server")
        wait("connect form") { has("music_server_connect") && has("music_server_url") }
        val base = "http://${server.hostName}:${server.port}"
        type("music_server_url", base)
        type("music_server_user", USER)
        type("music_server_password", "wrong-one")
        tap("music_server_connect_btn")
        wait("a wrong password is refused on screen") { has("music_server_error") && hasText("Wrong user name or password") }
        FirstRun.shot("r50_lossless_wrong_password")
        assertEquals("not saved after a refusal", null, MusicServer.config.value)

        type("music_server_password", PASSWORD)
        tap("music_server_connect_btn")
        wait("album list after connecting") { has("music_server_album") && hasText("Hi-Res Test Album") }
        val saved = File(ctx.filesDir, "music_server.json").readText()
        assertFalse("the password is not stored in plain text", saved.contains(PASSWORD))
        FirstRun.shot("r50_lossless_albums")

        tap("music_server_album")
        wait("song with its lossless badge") { has("music_server_song") && has("music_server_lossless") && hasText("FLAC · 24-bit / 96 kHz") }
        FirstRun.shot("r50_lossless_songs")
        seen.clear()
        tap("music_server_song")
        wait("the music player decodes lossless FLAC at 96 kHz", 30_000) {
            val c = vm().playbackState.value.audioCodec
            c?.lossless == true && c.sampleRate == 96_000
        }
        val stream = seen.firstOrNull { it.startsWith("stream?") }.orEmpty()
        log("stream request=${stream.replace(Regex("([ts])=[^&]+"), "$1=…")} codec=${vm().playbackState.value.audioCodec}")
        assertTrue("the original file is asked for (format=raw): $stream", "format=raw" in stream)
        assertFalse("no transcoding cap on Wi-Fi Hi-Res: $stream", "maxBitRate" in stream)
        val cur = vm().playbackState.value.currentTrack
        assertEquals("the queue keeps the unsigned id (no token)", "yusub:tr-1", cur?.uri)
        FirstRun.shot("r50_lossless_playing")
        // The Audio quality limit still applies: a non-lossless tier asks the server for at most that bitrate.
        AudioQuality.setWifi(ctx, AudioQuality.Tier.YOUTUBE); AudioQuality.setMobile(ctx, AudioQuality.Tier.YOUTUBE)
        val capped = MusicServer.resolve(ctx, "yusub:tr-1")
        assertTrue("capped stream on a 256 kbps tier", "maxBitRate=256" in capped && "format=mp3" in capped)
        log("R50LOSSLESS_RESULT PASS")
    }

    private companion object {
        const val USER = "yu-listener"
        const val PASSWORD = "r50-sesame"
    }
}
