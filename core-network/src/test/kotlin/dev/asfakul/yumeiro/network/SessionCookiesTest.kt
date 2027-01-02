/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Restructure P2-9a: the shared client's in-memory cookie store (`NetworkClient.cookies`), pinned in the pure module. */
class SessionCookiesTest {
    @Test fun savesMatchesAndExpires() {
        val jar = SessionCookies()
        val u = "https://cdn.example.com/v/1.m3u8".toHttpUrl()
        jar.save(u, emptyList())
        assertTrue(jar.cookiesFor(u).isEmpty())
        jar.save(u, listOf("tok=a; Path=/v", "old=x; Max-Age=0", "dom=d; Domain=example.com"))
        assertEquals(setOf("tok", "dom"), jar.cookiesFor(u).map { it.name }.toSet())
        // No Path: the default is the request's directory (/v), so the parent domain matches under /v only.
        assertEquals(setOf("dom"), jar.cookiesFor("https://example.com/v/2".toHttpUrl()).map { it.name }.toSet())
        assertTrue(jar.cookiesFor("https://example.com/other".toHttpUrl()).isEmpty())
        assertTrue(jar.cookiesFor("https://other.net/".toHttpUrl()).isEmpty())
        jar.save(u, listOf("tok=b; Path=/v"))
        assertEquals("b", jar.cookiesFor(u).single { it.name == "tok" }.value) // same name, domain and path: replaced
        jar.clear()
        assertTrue(jar.cookiesFor(u).isEmpty())
    }

    @Test fun keepsAtMost300() {
        val jar = SessionCookies()
        val u = "https://example.com/".toHttpUrl()
        jar.save(u, (1..350).map { "c$it=v" })
        assertEquals(300, jar.cookiesFor(u).size)
    }

    @Test fun mergesWithTheRequestsOwnCookieHeaderAndKeepsRedirectCookies() {
        MockWebServer().use { server ->
            server.start()
            val jar = SessionCookies()
            val client = OkHttpClient.Builder().addNetworkInterceptor(jar).build()
            server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "/next").addHeader("Set-Cookie", "hop=1").build())
            server.enqueue(MockResponse.Builder().body("ok").build())
            client.newCall(Request.Builder().url(server.url("/start")).header("Cookie", "user=me; hop=mine").build()).execute().use {
                assertEquals("ok", it.body.string())
            }
            assertEquals("user=me; hop=mine", server.takeRequest().headers["Cookie"])
            // The redirect hop's cookie is stored; the user's own header wins for a name it already has.
            assertEquals("user=me; hop=mine", server.takeRequest().headers["Cookie"])
            server.enqueue(MockResponse.Builder().body("again").build())
            client.newCall(Request.Builder().url(server.url("/x")).build()).execute().use { assertEquals("again", it.body.string()) }
            assertEquals("hop=1", server.takeRequest().headers["Cookie"])
            server.enqueue(MockResponse.Builder().body("merged").build())
            client.newCall(Request.Builder().url(server.url("/y")).header("Cookie", "user=me").build()).execute().use {
                assertEquals("merged", it.body.string())
            }
            assertEquals("user=me; hop=1", server.takeRequest().headers["Cookie"])
        }
    }
}
