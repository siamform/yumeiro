/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.ecosystem

import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.network.PublicOnly
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * SO-37: a Sora module chooses its manga image links, and the image fetch used the plain shared client, so a link could
 * point at the person's home network. Every module-chosen link now goes through [SoraAdapter.scriptClient], which carries
 * the SRC-2 [PublicOnly] guard. MockWebServer listens on loopback, which the guard refuses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SoraScriptClientTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val server = MockWebServer()

    @Before fun setUp() {
        PublicOnly.allowLoopbackForTests = false
        server.enqueue(MockResponse.Builder().body("image").build())
        server.start()
    }

    @After fun tearDown() {
        PublicOnly.allowLoopbackForTests = false
        runCatching { server.close() }
    }

    @Test fun moduleLinksCannotReachALocalAddress() {
        val client = SoraAdapter.scriptClient(ctx)
        assertTrue(client.networkInterceptors.contains(PublicOnly))
        val failure = runCatching { client.newCall(Request.Builder().url(server.url("/page.jpg")).build()).execute().close() }
        assertTrue("a local link must fail", failure.exceptionOrNull() is IOException)
        assertEquals(0, server.requestCount)
    }
}
