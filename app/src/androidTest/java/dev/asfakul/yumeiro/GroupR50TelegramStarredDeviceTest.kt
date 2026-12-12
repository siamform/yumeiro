/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.asfakul.yumeiro.online.telegram.td.TdHub
import dev.asfakul.yumeiro.online.telegram.td.TdJson
import dev.asfakul.yumeiro.online.telegram.td.TdTransport
import dev.asfakul.yumeiro.online.telegram.td.TgHomeFeed
import dev.asfakul.yumeiro.online.telegram.td.TgLibrary
import dev.asfakul.yumeiro.online.telegram.td.long
import dev.asfakul.yumeiro.online.telegram.td.type
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * r50 item 22 (owner: Telegram Home shows only 3-4 of the starred channels). The home's own loader
 * ([TgHomeFeed.starredPages], used by TelegramHome) against a TDLib stand-in with 8 starred chats: 5 send videos,
 * 2 send their videos as files (documents), 1 has none, and 1 of the video chats fails its search (history instead).
 * Every chat with videos gets a row, in the starred order. Log tag YuR50Star; R50STAR_RESULT PASS.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50TelegramStarredDeviceTest {
    private fun log(s: String) = Log.i("YuR50Star", s)

    private class ChatsTd : TdTransport {
        private val queue = LinkedBlockingQueue<String>()
        val searches = java.util.concurrent.atomic.AtomicInteger()
        override fun createClientId(): Int = 1
        private fun video(chat: Long, id: Long, doc: Boolean): JsonObject = buildJsonObject {
            put("@type", "message"); put("id", id); put("chat_id", chat); put("date", 1_700_000_000L + id)
            put("content", if (doc) buildJsonObject {
                put("@type", "messageDocument"); put("caption", buildJsonObject { put("text", "Ep $id") })
                put("document", buildJsonObject { put("file_name", "ep$id.mkv"); put("mime_type", "video/x-matroska"); put("document", buildJsonObject { put("@type", "file"); put("id", (chat * 100 + id).toInt()); put("size", 300_000_000L) }) })
            } else buildJsonObject {
                put("@type", "messageVideo"); put("caption", buildJsonObject { put("text", "Ep $id") })
                put("video", buildJsonObject { put("file_name", "ep$id.mp4"); put("mime_type", "video/mp4"); put("duration", 1400); put("width", 1280); put("height", 720); put("video", buildJsonObject { put("@type", "file"); put("id", (chat * 100 + id).toInt()); put("size", 200_000_000L) }) })
            })
        }
        override fun send(clientId: Int, request: String) {
            val o = TdJson.parseToJsonElement(request).jsonObject
            val extra = o["@extra"] ?: return
            val chat = o.long("chat_id")
            val filter = o["filter"]?.jsonObject?.type().orEmpty()
            val answer: JsonObject = when (o.type()) {
                "searchChatMessages" -> {
                    searches.incrementAndGet()
                    if (chat == 5L) buildJsonObject { put("@type", "error"); put("code", 400); put("message", "SEARCH_FAILED") }
                    else {
                        val list = when {
                            chat == 8L -> emptyList()
                            chat in setOf(3L, 6L) && filter == "searchMessagesFilterDocument" -> (1L..4L).map { video(chat, it, doc = true) }
                            chat in setOf(3L, 6L) -> emptyList()
                            filter == "searchMessagesFilterVideo" -> (1L..15L).map { video(chat, it, doc = false) }
                            else -> emptyList()
                        }
                        buildJsonObject { put("@type", "foundChatMessages"); put("total_count", list.size); put("messages", buildJsonArray { list.forEach { add(it) } }) }
                    }
                }
                "getChatHistory" -> buildJsonObject { put("@type", "messages"); put("total_count", 3); put("messages", buildJsonArray { (1L..3L).forEach { add(video(chat, it, doc = false)) } }) }
                else -> buildJsonObject { put("@type", "ok") }
            }
            queue.put(buildJsonObject { answer.forEach { (k, v) -> put(k, v) }; put("@extra", extra); put("@client_id", clientId) }.toString())
        }
        override fun receive(timeoutSeconds: Double): String? = queue.poll((timeoutSeconds * 1000).toLong(), TimeUnit.MILLISECONDS)
        override fun execute(request: String): String? = null
    }

    @Test fun everyStarredChatWithVideosGetsARow() {
        val td = ChatsTd()
        val lib = TgLibrary(TdHub(td, pollSeconds = 0.1).newClient())
        val starred = listOf(7L, 1L, 2L, 3L, 4L, 5L, 6L, 8L)
        val pages = runBlocking { withTimeout(30_000) { TgHomeFeed.starredPages(lib, starred) } }
        val rows = TgHomeFeed.chatRows(starred, pages)
        log("rows=${rows.map { it.chatId to it.videos.size }} searches=${td.searches.get()}")
        assertEquals("one row per starred chat with videos, in starred order", listOf(7L, 1L, 2L, 3L, 4L, 5L, 6L), rows.map { it.chatId })
        assertEquals("video chats show the row limit", TgHomeFeed.ROW_LIMIT, rows.first { it.chatId == 1L }.videos.size)
        assertEquals("videos sent as files count", 4, rows.first { it.chatId == 3L }.videos.size)
        assertEquals("a failed search falls back to the history", 3, rows.first { it.chatId == 5L }.videos.size)
        assertTrue("newest first", rows.first { it.chatId == 1L }.videos.let { v -> v.zipWithNext().all { (a, b) -> a.date >= b.date } })
        log("R50STAR_RESULT PASS")
    }
}
