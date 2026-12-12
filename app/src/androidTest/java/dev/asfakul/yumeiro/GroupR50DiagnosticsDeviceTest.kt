/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.asfakul.yumeiro.diagnostics.DiagLog
import dev.asfakul.yumeiro.network.NetworkClient
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * r50 item 30 (owner: one diagnostics log). Real requests through the app's shared HTTP client: a server error and a
 * refused connection are written to the diagnostics log (and its file on the phone) with the host and code but
 * without the query, token or e-mail; Settings → Crash reports → Diagnostics log shows them under Network.
 * Log tag YuR50Diag; R50DIAG_RESULT PASS.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50DiagnosticsDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun log(s: String) = Log.i("YuR50Diag", s)
    private lateinit var server: ServerSocket

    @After fun stop() { runCatching { server.close() } }

    private fun text(tag: String): String = runCatching {
        rule.onAllNodes(androidx.compose.ui.test.hasTestTag(tag) or androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag(tag)), true).fetchSemanticsNodes().joinToString(" ") { n ->
            (n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }).orEmpty()
        }
    }.getOrDefault("")
    private fun has(tag: String) = runCatching { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    @Test fun networkProblemsReachTheDiagnosticsLogScrubbed() {
        server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                runCatching {
                    s.use {
                        val r = it.getInputStream().bufferedReader()
                        while (true) { val l = r.readLine() ?: break; if (l.isEmpty()) break }
                        it.getOutputStream().write("HTTP/1.1 500 Internal Server Error\r\nContent-Length: 2\r\nConnection: close\r\n\r\nno".toByteArray())
                    }
                }
            }
        }
        val ctx = rule.activity.applicationContext
        val client = NetworkClient.get(ctx)
        val port = server.localPort
        val secret = "zz9SecretTokenValue"
        client.newCall(okhttp3.Request.Builder().url("http://127.0.0.1:$port/api/feed?token=$secret&mail=someone@example.com").build()).execute().close()
        // A port nobody listens on: the connection is refused.
        val dead = ServerSocket(0).let { val p = it.localPort; it.close(); p }
        runCatching { client.newCall(okhttp3.Request.Builder().url("http://127.0.0.1:$dead/x?key=$secret").build()).execute().close() }

        val net = DiagLog.events().filter { it.cat == DiagLog.Cat.NETWORK && it.where == "127.0.0.1" }
        log("network events: $net")
        assertTrue("the server error is logged: $net", net.any { "HTTP 500" in it.msg && "/api" in it.msg })
        assertTrue("the refused connection is logged: $net", net.any { "failed" in it.msg })
        assertFalse("no token or query in the log: $net", net.any { secret in it.msg || "someone@" in it.msg || "token=" in it.msg })
        DiagLog.flushNow()
        val file = File(File(ctx.filesDir, "diag"), "events.jsonl").readText()
        assertTrue("written to the phone's log file", "HTTP 500" in file)
        assertFalse("no token in the log file", secret in file)

        rule.runOnUiThread {
            rule.activity.setContent { dev.asfakul.yumeiro.ui.theme.MTPlayerTheme { dev.asfakul.yumeiro.ui.screens.settings.CrashReportsCard() } }
        }
        rule.waitUntil(15_000) { has("diag_log_open") }
        rule.onAllNodesWithTag("diag_log_open", true)[0].performClick()
        rule.waitUntil(10_000) { has("diag_cat_NETWORK") }
        rule.onAllNodesWithTag("diag_cat_NETWORK", true)[0].performClick()
        rule.waitForIdle()
        val shown = text("diag_text")
        log("shown: ${shown.take(400)}")
        FirstRun.shot("gr50diag_log")
        assertTrue("the Network filter shows the server error: ${shown.take(300)}", "HTTP 500" in shown && "127.0.0.1" in shown)
        assertFalse("the Network filter shows no app-start lines: ${shown.take(300)}", "started ·" in shown)
        assertFalse("nothing secret on screen", secret in shown)
        log("R50DIAG_RESULT PASS")
    }
}
