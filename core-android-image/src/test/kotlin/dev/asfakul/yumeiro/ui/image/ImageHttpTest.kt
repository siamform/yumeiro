/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.image

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Restructure P2-20: ImageHttp left :app, so the app version reaches the picture User-Agent through the `versionName`
 * hook. The text is the one NBUG-14 (NB14-2) sent before the move, and a request's own User-Agent (a channel's
 * headers) still wins. Real OkHttp calls to a local MockWebServer with only [ImageHttp.namedAgent] added.
 */
class ImageHttpTest {
    private val server = MockWebServer().apply { start() }
    private val client = OkHttpClient.Builder().addInterceptor(ImageHttp.namedAgent).build()
    private val named = "Yumeiro/2.7.3 (https://github.com/siamform/yumeiro)"

    @Before fun setUp() {
        ImageHttp.versionName = "2.7.3"
    }

    @After fun tearDown() {
        ImageHttp.versionName = ""
        server.close()
    }

    private fun send(request: Request.Builder): String? {
        server.enqueue(MockResponse.Builder().body("ok").build())
        client.newCall(request.url(server.url("/logo.png")).build()).execute().close()
        return server.takeRequest().headers["User-Agent"]
    }

    @Test fun theAgentNamesTheAppVersion() {
        assertEquals(named, ImageHttp.userAgent())
    }

    @Test fun aRequestWithoutAnAgentGetsTheNamedOne() {
        assertEquals(named, send(Request.Builder()))
    }

    @Test fun aRequestsOwnAgentWins() {
        assertEquals("VLC/3.0.20 LibVLC/3.0.20", send(Request.Builder().header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")))
    }
}
