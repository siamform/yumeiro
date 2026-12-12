/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.PlayingNow
import dev.asfakul.yumeiro.online.telegram.td.TdFileSource
import dev.asfakul.yumeiro.online.telegram.td.TdHub
import dev.asfakul.yumeiro.online.telegram.td.TdJson
import dev.asfakul.yumeiro.online.telegram.td.TdTransport
import dev.asfakul.yumeiro.online.telegram.td.TgLibrary
import dev.asfakul.yumeiro.online.telegram.td.type
import dev.asfakul.yumeiro.player.PlaybackDiagnostics
import dev.asfakul.yumeiro.stream.StreamFormat
import dev.asfakul.yumeiro.stream.StreamRequest
import dev.asfakul.yumeiro.stream.local.LocalStreamServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * r50 item 38 (owner: Telegram videos buffer, mostly on low-RAM phones; idea: pause the home's background loading
 * while a video plays). While the real full-screen player plays a Telegram video (TDLib stand-in [TdLikeFiles] ->
 * [TdFileSource] -> local server -> default player), Telegram's background loads (thumbnails, a starred chat's
 * newest videos, chat counts, the all-chats feed) send nothing to TDLib; they go on once the player closes.
 * Log tag YuR50Tg; R50TG_RESULT PASS.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50TelegramYieldDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun log(s: String) = Log.i("YuR50Tg", s)
    private var td: TdLikeFiles? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After fun tearDown() { scope.cancel(); td?.stop() }

    /** A TDLib for the feed side: records every request type and answers each with an empty result. */
    private class FeedTd : TdTransport {
        val seen = ConcurrentLinkedQueue<String>()
        private val queue = LinkedBlockingQueue<String>()
        override fun createClientId(): Int = 1
        override fun send(clientId: Int, request: String) {
            val o = TdJson.parseToJsonElement(request).jsonObject
            val type = o.type()
            seen.add(type)
            val extra = o["@extra"] ?: return
            val answer = when (type) {
                "downloadFile" -> buildJsonObject {
                    put("@type", "file"); put("id", 5); put("size", 10L)
                    put("local", buildJsonObject { put("@type", "localFile"); put("path", "/dev/null"); put("is_downloading_completed", true) })
                }
                "searchChatMessages", "searchMessages" -> buildJsonObject { put("@type", "foundChatMessages"); put("total_count", 0); put("messages", buildJsonArray { }) }
                else -> buildJsonObject { put("@type", "count"); put("count", 0) }
            }
            queue.put(buildJsonObject { answer.forEach { (k, v) -> put(k, v) }; put("@extra", extra); put("@client_id", clientId) }.toString())
        }
        override fun receive(timeoutSeconds: Double): String? = queue.poll((timeoutSeconds * 1000).toLong(), TimeUnit.MILLISECONDS)
        override fun execute(request: String): String? = null
    }

    @Test fun backgroundTelegramLoadsWaitWhileTheVideoPlays() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        FirstRun.toTabs(rule)
        rule.waitUntil(30_000) { FirstRun.hasNav(rule, "nav_tab_yumix") }
        val feed = FeedTd()
        val lib = TgLibrary(TdHub(feed, pollSeconds = 0.2).newClient())
        // Nothing plays: a thumbnail goes to TDLib at once.
        assertEquals("/dev/null", runBlocking { withTimeout(10_000) { lib.smallFile(5) } })
        assertTrue("thumbnail asked before playback", feed.seen.contains("downloadFile"))
        feed.seen.clear()

        val bytes = inst.context.assets.open("telegram/tg_moov_end.mp4").use { it.readBytes() }
        val fake = TdLikeFiles(bytes, File(ctx.cacheDir, "tg-r50-${System.nanoTime()}.mp4"), bytesPerSecond = 3L * 1024 * 1024).also { td = it }
        val src = TdFileSource(TdHub(fake, pollSeconds = 0.2).newClient(), TdLikeFiles.FILE_ID, bytes.size.toLong(), "video/mp4", window = TdFileSource.PLAY_WINDOW)
        val url = LocalStreamServer.shared.publish(src)
        PlaybackDiagnostics.reset("")
        rule.runOnUiThread {
            dev.asfakul.yumeiro.stream.IncomingMedia.open(ctx, StreamRequest(url = url, title = "Telegram yield test", format = StreamFormat.PROGRESSIVE))
        }
        rule.waitUntil(45_000) { PlaybackDiagnostics.state.value.firstFrame }
        rule.waitUntil(5_000) { PlayingNow.covered }
        log("playing, covered=${PlayingNow.covered}")

        val thumb = scope.async { lib.smallFile(5) }
        val newest = scope.async { lib.newestVideos(42L, 10) }
        val counts = scope.async { lib.counts(42L) }
        val recent = scope.async { lib.recentVideos(20) }
        SystemClock.sleep(4_000)
        val during = feed.seen.toList()
        log("requests while playing: $during")
        FirstRun.shot("gr50tg_playing")
        assertTrue("Telegram's background loads went to TDLib while the video played: $during", during.isEmpty())
        assertFalse("the thumbnail load finished while the video played", thumb.isCompleted)

        // Close the player: everything that waited goes on.
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntil(15_000) {
            if (PlayingNow.covered) rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            SystemClock.sleep(300)
            !PlayingNow.covered
        }
        val path = runBlocking { withTimeout(15_000) { newest.await(); counts.await(); recent.await(); thumb.await() } }
        val after = feed.seen.toList()
        log("requests after closing: $after")
        assertEquals("/dev/null", path)
        assertTrue("the waiting loads ran after the player closed: $after", after.contains("downloadFile") && after.contains("searchChatMessages") && after.contains("searchMessages"))
        LocalStreamServer.shared.unpublish(url); src.close()
        log("R50TG_RESULT PASS")
    }
}
