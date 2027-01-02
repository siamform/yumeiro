/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

/**
 * Restructure P2-9a (plan: "unit tests for PublicOnly, AccountCookies, CrossHostCookies first"): the cookie rules that
 * keep a signed-in session away from script sources and other sites (r55 SEC, r56 SEC3, r57 SEC4-1), pinned in the
 * pure module. Real OkHttp calls to a local MockWebServer; a fixed [Dns] maps any host name to it.
 */
class CookieSafetyTest {
    private val server = MockWebServer().apply { start() }
    private val toServer = Dns { listOf(InetAddress.getByName(server.hostName)) }

    @After fun tearDown() = server.close()

    private fun url(host: String) = "http://$host:${server.port}/p"

    @Test fun accountHosts() {
        val yes = listOf(
            "youtube.com", "m.youtube.com", "music.youtube.com", "YouTube.COM", "youtube.com.", " www.youtube.com ",
            "google.com", "accounts.google.com", "google.de", "google.co.uk", "www.google.com.bd", "myaccount.google.co.jp",
        )
        val no = listOf(
            null, "", "youtube", "notyoutube.com", "youtube.com.evil.net", "googleapis.com", "notgoogle.com", "google",
            "google.evil.example", "google.co.uk.evil", "google.co.uk.de", "google.info", "google.c0m", "example.org", "ytimg.com",
        )
        for (h in yes) assertTrue("account host: $h", AccountCookies.isAccountHost(h))
        for (h in no) assertFalse("not an account host: $h", AccountCookies.isAccountHost(h))
        assertTrue(AccountCookies.isAccountUrl(" https://accounts.google.com/x?y=1"))
        assertFalse(AccountCookies.isAccountUrl("https://example.org/google.com"))
        assertFalse(AccountCookies.isAccountUrl("not a url ::"))
    }

    @Test fun stripDropsCookiesBothWaysOnAccountHostsOnly() {
        val client = OkHttpClient.Builder().dns(toServer).addNetworkInterceptor(AccountCookies.Strip).build()
        for ((host, account) in listOf("www.youtube.com" to true, "accounts.google.com" to true, "example.org" to false)) {
            server.enqueue(MockResponse.Builder().addHeader("Set-Cookie", "sid=1").body("ok").build())
            val response = client.newCall(Request.Builder().url(url(host)).header("Cookie", "SAPISID=secret").build()).execute()
            val sent = server.takeRequest()
            response.use {
                assertEquals(host, if (account) null else "SAPISID=secret", sent.headers["Cookie"])
                assertEquals(host, if (account) null else "sid=1", it.header("Set-Cookie"))
                assertEquals("ok", it.body.string())
            }
        }
    }

    @Test fun scriptJarNeverReadsOrWritesAccountCookies() {
        val loads = mutableListOf<String>()
        val saves = mutableListOf<String>()
        val inner = object : CookieJar {
            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                loads += url.host
                return listOf(Cookie.Builder().name("a").value("b").domain(url.host).build())
            }
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { saves += url.host }
        }
        val jar = AccountCookies.ScriptJar(inner)
        val c = listOf(Cookie.Builder().name("x").value("y").domain("example.org").build())
        assertEquals(emptyList<Cookie>(), jar.loadForRequest("https://www.youtube.com/".toHttpUrl()))
        jar.saveFromResponse("https://www.google.com/".toHttpUrl(), c)
        assertEquals(1, jar.loadForRequest("https://example.org/".toHttpUrl()).size)
        jar.saveFromResponse("https://example.org/".toHttpUrl(), c)
        assertEquals(listOf("example.org"), loads)
        assertEquals(listOf("example.org"), saves)
    }

    @Test fun crossHostStripKeepsTheSiteAndDropsOnlyAddedPairs() {
        val base = Request.Builder().url("https://example.com/a").header("Cookie", "cf=1; own=2").build()
        val tagged = CrossHostCookies.tag(base, base.newBuilder(), listOf("cf=1")).build()
        assertEquals(setOf("cf=1"), tagged.tag(CrossHostCookies.Added::class.java)!!.pairs)
        // More pairs for the same host add up; a different host starts over.
        val more = CrossHostCookies.tag(tagged, tagged.newBuilder(), listOf("b=3")).build()
        assertEquals(setOf("cf=1", "b=3"), more.tag(CrossHostCookies.Added::class.java)!!.pairs)
        val moved = more.newBuilder().url("https://other.net/").build()
        val restarted = CrossHostCookies.tag(moved, moved.newBuilder(), listOf("z=9")).build()
        assertEquals(CrossHostCookies.Added::class.java.let { restarted.tag(it)!!.host to restarted.tag(it)!!.pairs }, "other.net" to setOf("z=9"))

        assertEquals(base, CrossHostCookies.strip(base)) // no tag: untouched
        for (site in listOf("https://example.com/b", "https://www.example.com/", "https://cdn.www.example.com/")) {
            val hop = tagged.newBuilder().url(site).build()
            assertEquals(site, hop, CrossHostCookies.strip(hop))
        }
        // Added on www.example.com, a hop up to example.com is the same site too.
        val fromWww = Request.Builder().url("https://www.example.com/").header("Cookie", "cf=1").build()
        val upHop = CrossHostCookies.tag(fromWww, fromWww.newBuilder(), listOf("cf=1")).build().newBuilder().url("https://example.com/").build()
        assertEquals(upHop, CrossHostCookies.strip(upHop))
        val away = CrossHostCookies.strip(tagged.newBuilder().url("https://evil.example.net/").build())
        assertEquals("own=2", away.header("Cookie"))
        assertNull(away.tag(CrossHostCookies.Added::class.java))
        val allAdded = Request.Builder().url("https://example.com/").header("Cookie", " cf=1 ;; ").build()
        val gone = CrossHostCookies.strip(CrossHostCookies.tag(allAdded, allAdded.newBuilder(), listOf("cf=1")).build().newBuilder().url("https://x.org/").build())
        assertNull(gone.header("Cookie"))
    }

    @Test fun crossHostCookiesOnARealRedirect() {
        val client = OkHttpClient.Builder().dns(toServer).addNetworkInterceptor(CrossHostCookies).build()
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", url("other.net")).build())
        server.enqueue(MockResponse.Builder().body("there").build())
        val first = Request.Builder().url(url("site.example")).header("Cookie", "cf=1; mine=2").build()
        client.newCall(CrossHostCookies.tag(first, first.newBuilder(), listOf("cf=1")).build()).execute().use {
            assertEquals("there", it.body.string())
        }
        assertEquals("cf=1; mine=2", server.takeRequest().headers["Cookie"])
        assertEquals("mine=2", server.takeRequest().headers["Cookie"])
    }
}
