/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.player.PlaybackDiagnostics
import dev.asfakul.yumeiro.player.PlaybackSession
import dev.asfakul.yumeiro.ui.navigation.NavPrefs
import dev.asfakul.yumeiro.watch.WatchTogether
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * r48 item 41 Watch together, on the device with the real UI and the real server (api.yumeiro.click):
 *  a: same Wi-Fi: a room hosted from the Watch together page takes a guest's change (POST /action) as the room's newest
 *     state, and every guest gets it from /state.
 *  b: over the internet: "Start a room" gets a 6-character code from Yumeiro's server; a second person (a real WebSocket
 *     client in this test) joins with the code, both appear in the room, and the second person's change (a title from a
 *     source this phone lacks) reaches the phone, which says what to install.
 *  c: the player's More menu has "Watch together" and opens its sheet with Start a room / Join with a code.
 * Log tag YuR48WT; R48WT_<x>_RESULT PASS lines are the evidence.
 */
@RunWith(AndroidJUnit4::class)
@org.junit.FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
class GroupR48WatchTogetherDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun log(s: String) = Log.i("YuR48WT", s)
    private fun has(tag: String) = rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty()
    private fun hasText(t: String) = rule.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun wait(what: String, ms: Long = 30_000, cond: () -> Boolean) {
        val ok = runCatching { rule.waitUntil(ms) { cond() }; true }.getOrDefault(false)
        if (!ok) FirstRun.shot("r48wt_${what.replace(' ', '_')}")
        assertTrue("$what (after ${ms}ms) · status=${WatchTogether.status.value} · ${FirstRun.onScreen(rule)}", ok)
    }
    private fun tap(tag: String) = FirstRun.tapVisible(rule, tag)
    private var clip: Uri? = null

    @Before fun setUp() {
        listOf("android.permission.READ_MEDIA_VIDEO", "android.permission.READ_EXTERNAL_STORAGE", "android.permission.POST_NOTIFICATIONS")
            .forEach { runCatching { inst.uiAutomation.grantRuntimePermission(ctx.packageName, it) } }
        FirstRun.toTabs(rule)
    }

    @After fun tearDown() {
        runCatching { inst.runOnMainSync { WatchTogether.leave(ctx) } }
        runCatching { inst.runOnMainSync { NavPrefs.setShortcut(ctx, NavPrefs.Shortcut.WATCH_TOGETHER, false) } }
        runCatching { rule.runOnUiThread { PlaybackSession.releaseNow() } }
        clip?.let { TestClip.remove(ctx, it, NAME) }
    }

    private fun openPage() {
        inst.runOnMainSync { NavPrefs.setShortcut(ctx, NavPrefs.Shortcut.WATCH_TOGETHER, true) }
        // On TV the shortcut sits on the side rail as tv_nav_shortcut_* (FirstRun.navTag).
        val tag = "nav_shortcut_${NavPrefs.Shortcut.WATCH_TOGETHER.id}"
        wait("shortcut", 15_000) { FirstRun.hasNav(rule, tag) }
        tap(FirstRun.navTag(rule, tag))
        wait("Watch together page") { has("watch_together") }
    }

    private fun http(url: String, code: String, post: String? = null): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 3_000; c.readTimeout = 3_000
        c.setRequestProperty("x-room-code", code); c.setRequestProperty("x-guest", "r48-test")
        if (post != null) { c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("content-type", "application/json"); c.outputStream.use { it.write(post.toByteArray()) } }
        return try {
            val status = c.responseCode
            status to ((if (status < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty())
        } finally { c.disconnect() }
    }

    @Test fun a_sameWifiGuestChangeBecomesTheRoomsState() {
        openPage()
        FirstRun.scrollTo(rule, "wt_host")
        tap("wt_host")
        wait("hosting", 10_000) { WatchTogether.status.value.role == WatchTogether.Role.HOST }
        val s = WatchTogether.status.value
        val port = s.address.substringAfterLast(':').toInt()
        val before = JSONObject(http("http://127.0.0.1:$port/state", s.code).second).optLong("seq")
        val guest = JSONObject().put("api", "R48 No Such Source").put("url", "https://example.invalid/show").put("index", 2).put("title", "Ep 3")
            .put("positionMs", 90_000).put("playing", false).toString()
        val (code, body) = http("http://127.0.0.1:$port/action", s.code, guest)
        assertEquals("action answered: $body", 200, code)
        val after = JSONObject(http("http://127.0.0.1:$port/state", s.code).second)
        assertTrue("seq went up: $before -> $after", after.optLong("seq") > before)
        assertEquals("R48 No Such Source", after.optString("api")); assertEquals(2, after.optInt("index")); assertEquals(90_000, after.optLong("positionMs"))
        assertEquals("wrong code refused", 403, http("http://127.0.0.1:$port/action", if (s.code == "1000") "1001" else "1000", guest).first)
        // The host tries to follow (it does not have the source) and says so.
        wait("host says what to install", 15_000) { WatchTogether.status.value.message?.contains("R48 No Such Source") == true }
        log("R48WT_A_RESULT PASS · guest action seq ${after.optLong("seq")} pos=${after.optLong("positionMs")}")
    }

    @Test fun b_internetRoomWithASecondPerson() {
        openPage()
        FirstRun.scrollTo(rule, "wt_online_start")
        tap("wt_online_start")
        wait("room code from the server", 30_000) { WatchTogether.status.value.code.length == WatchTogether.ROOM_CODE_LENGTH && WatchTogether.status.value.connected }
        wait("code on screen", 10_000) { has("wt_online_code") }
        val code = WatchTogether.status.value.code
        log("room $code")
        // A second person: a real WebSocket client on the same server.
        val got = CopyOnWriteArrayList<JSONObject>()
        val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
        val ws: WebSocket = client.newWebSocket(Request.Builder().url("https://${BuildConfig.CLOUD_HOST}/v1/watch/$code?id=r48friend&name=Friend").build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) { got.add(JSONObject(text)) }
        })
        try {
            wait("both in the room", 20_000) { WatchTogether.status.value.people.size == 2 && hasText("Friend") }
            assertTrue("the friend sees the phone too", got.any { it.optString("t") == "people" && it.optJSONArray("people")!!.length() == 2 })
            ws.send(JSONObject().put("t", "state").put("s", JSONObject().put("api", "R48 No Such Source").put("url", "https://example.invalid/show")
                .put("index", 0).put("title", "Ep 1").put("positionMs", 1_000).put("playing", true)).toString())
            wait("the friend's change reached the phone", 20_000) { WatchTogether.status.value.state.api == "R48 No Such Source" }
            wait("the phone says what to install", 15_000) { WatchTogether.status.value.message?.contains("R48 No Such Source") == true }
            tap("wt_leave")
            wait("left", 10_000) { WatchTogether.status.value.role == WatchTogether.Role.NONE }
            wait("the friend sees the phone leave", 10_000) { got.lastOrNull { it.optString("t") == "people" }?.optJSONArray("people")?.length() == 1 }
            log("R48WT_B_RESULT PASS · internet room $code, 2 people, change received, leave seen")
        } finally { ws.close(1000, "done") }
    }

    @Test fun c_playerMenuOpensWatchTogether() {
        clip = TestClip.put(ctx, NAME, asset = "yumeiro_test_clip.mp4")
        rule.runOnUiThread { PlaybackSession.releaseNow() }
        PlaybackDiagnostics.reset("")
        wait("Videos tab") { FirstRun.hasNav(rule, "nav_tab_yumix") }
        tap("nav_tab_yumix")
        wait("video source switch", 20_000) { has("space_tile_device_videos") || has("yumix_logo") }
        if (!has("space_tile_device_videos")) tap("yumix_logo")
        wait("device source", 15_000) { has("space_tile_device_videos") }
        tap("space_tile_device_videos")
        val title = NAME.substringBeforeLast('.')
        repeat(4) {
            if (hasText(title)) return@repeat
            if (hasText("YumeiroTest")) runCatching { rule.onAllNodesWithText("YumeiroTest", substring = true)[0].performClick() }
            else if (has("video_rescan_btn")) runCatching { tap("video_rescan_btn") }
            runCatching { rule.waitUntil(10_000) { hasText(title) || hasText("YumeiroTest") } }
        }
        wait("the clip", 30_000) { hasText(title) }
        FirstRun.openClip(rule, title)
        wait("first frame", 60_000) { PlaybackDiagnostics.state.value.firstFrame }
        repeat(5) {
            if (has("video_together_menu")) return@repeat
            if (!has("video_more_btn")) runCatching { rule.onAllNodesWithTag("video_player_root", true)[0].performClick() }
            runCatching { rule.waitUntil(3_000) { has("video_more_btn") } }
            if (has("video_more_btn")) runCatching { rule.onAllNodesWithTag("video_more_btn", true)[0].performClick() }
            runCatching { rule.waitUntil(3_000) { has("video_together_menu") } }
        }
        wait("Watch together in the More menu", 5_000) { has("video_together_menu") }
        rule.onAllNodesWithTag("video_together_menu", true)[0].performClick()
        wait("sheet", 10_000) { has("watch_together_sheet") && has("wt_online_start") && has("wt_online_join") }
        assertTrue("still playing under the sheet", PlaybackSession.playerForTest != null)
        log("R48WT_C_RESULT PASS · player menu → Watch together sheet")
    }

    companion object { const val NAME = "yumeiro_r48wt_clip.mp4" }
}
