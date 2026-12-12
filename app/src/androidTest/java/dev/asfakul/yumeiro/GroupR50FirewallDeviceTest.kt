/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import android.webkit.CookieManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.OnlineRuntime
import dev.asfakul.yumeiro.online.web.BrowserCheck
import dev.asfakul.yumeiro.online.web.VerificationCenter
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/**
 * r50 item 1 (owner: "extensions show a firewall error in Yumeiro but work in CloudStream, AnymeX, Zangetsu").
 *
 * Found on animepahe.pw (12 Dec 2026): Cloudflare answers an app's HTTP client with its "Sorry, you have been blocked"
 * page (403, Server: cloudflare, cf-error-details), while a browser on the same network gets a check it passes. This
 * local site does the same: a plain HTTP client gets the block page; the WebView (a browser navigation, which sends
 * Sec-Fetch-Mode: navigate or X-Requested-With) gets the site with its pass cookie; with the pass every request works.
 * The request goes through the real extension client (what CloudStream extensions' `app` uses). Before r50 the block page
 * came back to the extension (firewall error); now the silent WebView pass clears it and the extension gets the page.
 * Log tag YuR50Fw. A real Cloudflare site on a home network stays on MANUAL_TESTS.md (M50-1).
 */
@RunWith(AndroidJUnit4::class)
class GroupR50FirewallDeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private lateinit var server: MockWebServer
    private lateinit var base: String
    private lateinit var host: String
    private val blocks = AtomicInteger()
    private val browserVisits = AtomicInteger()
    private val contentPages = AtomicInteger()

    @Before fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val passed = request.headers["Cookie"].orEmpty().contains("cf_clearance=$PASS")
                if (passed) {
                    contentPages.incrementAndGet()
                    return MockResponse.Builder().code(200).addHeader("Content-Type", "text/html; charset=UTF-8").body(CONTENT).build()
                }
                val browser = request.headers["Sec-Fetch-Mode"].equals("navigate", true) || request.headers["X-Requested-With"] != null
                if (browser) {
                    browserVisits.incrementAndGet()
                    return MockResponse.Builder().code(200).addHeader("Content-Type", "text/html; charset=UTF-8")
                        .addHeader("Set-Cookie", "cf_clearance=$PASS; Path=/; Max-Age=3600").body(CONTENT).build()
                }
                blocks.incrementAndGet()
                return MockResponse.Builder().code(403).addHeader("Server", "cloudflare").addHeader("cf-ray", "8f00000000000001-DAC")
                    .addHeader("Content-Type", "text/html; charset=UTF-8").body(BLOCK_PAGE).build()
            }
        }
        server.start()
        host = server.hostName
        base = "http://$host:${server.port}"
        OnlineRuntime.init(ctx)
        BrowserCheck.init(ctx)
        VerificationCenter.init(ctx)
        VerificationCenter.forget(host)
        BrowserCheck.forget(host)
        clearCookies()
    }

    @After fun tearDown() {
        runCatching { VerificationCenter.forget(host) }
        runCatching { BrowserCheck.forget(host) }
        clearCookies()
        runCatching { server.close() }
    }

    private fun clearCookies() {
        val done = java.util.concurrent.CountDownLatch(1)
        inst.runOnMainSync { CookieManager.getInstance().removeAllCookies { done.countDown() } }
        done.await(5, java.util.concurrent.TimeUnit.SECONDS)
    }

    @Test fun firewallPageApsGetIsPassedInTheWebView() {
        val client = OnlineRuntime.extensionClient(ctx)
        val (code, body) = client.newCall(Request.Builder().url("$base/latest").build()).execute().use { it.code to it.body.string() }
        Log.i(TAG, "R50_FW code=$code blocks=${blocks.get()} browser=${browserVisits.get()} content=${contentPages.get()}")
        assertEquals("the extension got the firewall page (blocks=${blocks.get()}, browser=${browserVisits.get()})", 200, code)
        assertTrue("the extension did not get the site's page", "Yu Pass Film" in body)
        // Later requests reuse the pass: no second block, no second WebView.
        val again = client.newCall(Request.Builder().url("$base/search?q=yu").build()).execute().use { it.code }
        Log.i(TAG, "R50_FW_AGAIN code=$again blocks=${blocks.get()} browser=${browserVisits.get()}")
        assertEquals(200, again)
        assertEquals("the pass was not reused", 1, blocks.get())
    }

    private companion object {
        const val TAG = "YuR50Fw"
        const val PASS = "yu-r50-pass"
        const val CONTENT = "<html><head><title>Yu site</title></head><body><a href=\"/f/1\">Yu Pass Film</a></body></html>"
        const val BLOCK_PAGE = "<!DOCTYPE html><html><head><title>Attention Required! | Cloudflare</title></head><body>" +
            "<div id=\"cf-wrapper\"><div id=\"cf-error-details\"><h1>Sorry, you have been blocked</h1>" +
            "<h2>You are unable to access this site</h2></div></div>" +
            "<script src=\"/cdn-cgi/challenge-platform/scripts/jsd/main.js\"></script></body></html>"
    }
}
