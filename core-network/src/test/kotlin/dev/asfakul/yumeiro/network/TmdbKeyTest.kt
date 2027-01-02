/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * r75 (owner, 25 Dec): the person's own TMDB key; Yumeiro Cloud's shared key stays the default. The rules moved from
 * `:app` with the interceptor (restructure P2-9d-2b); the app's `TmdbKeyWiringTest` keeps the wiring checks.
 */
class TmdbKeyTest {
    private val v3 = "0123456789abcdef0123456789abcdef"
    // A fake v4-shaped token, joined at run time so secret scanners do not read it as a real one.
    private val v4 = listOf("eyJhbGciOiJIUzI1NiJ9", "eyJzdWIiOiJhYmNkZWYxMjM0NTYifQ", "c2lnbmF0dXJlLXZhbHVl").joinToString(".")

    @After fun reset() {
        TmdbKey.savedKey = { "" }
        TmdbKey.cloudHosts = emptySet()
    }

    @Test fun onlyTheFormsTmdbIssuesAreKeys() {
        assertTrue(TmdbKey.valid(v3)); assertTrue(TmdbKey.valid(v4))
        assertTrue(TmdbKey.isV3(v3)); assertFalse(TmdbKey.isV3(v4))
        for (bad in listOf("", "short", v3.uppercase(), v3 + "0", "eyJ.a.b", "x".repeat(2000), "$v3\n")) assertFalse(bad, TmdbKey.valid(bad))
    }

    @Test fun theKeyGoesOnlyToYumeiroCloudHubCalls() {
        val hosts = setOf("api.yumeiro.click", "hub.example.org")
        assertTrue(TmdbKey.applies("https", "api.yumeiro.click", "/v1/hub/title", hosts))
        assertTrue(TmdbKey.applies("https", "hub.example.org", "/v1/hub/catalog", hosts))
        assertFalse(TmdbKey.applies("http", "api.yumeiro.click", "/v1/hub/title", hosts))
        assertFalse(TmdbKey.applies("https", "api.yumeiro.click", "/v1/devices", hosts))
        assertFalse(TmdbKey.applies("https", "api.themoviedb.org", "/v1/hub/title", hosts))
        assertFalse(TmdbKey.applies("https", "evil.api.yumeiro.click", "/v1/hub/title", hosts))
        assertEquals("X-Tmdb-Key", TmdbKey.HEADER)
    }

    /** P2-9d-2b: before the app sets the hooks there is no key and no Cloud host; blank host names are dropped. */
    @Test fun theHooksStartEmptyAndDropBlankHosts() {
        assertNull(TmdbKey.current())
        assertEquals(emptySet<String>(), TmdbKey.cloudHosts)
        TmdbKey.cloudHosts = setOf("api.yumeiro.click", "", " ")
        assertEquals(setOf("api.yumeiro.click"), TmdbKey.cloudHosts)
    }

    /** The saved key is read on every call; only a valid one counts, and scrapers get only the v3 form, as JSON. */
    @Test fun theSavedKeyIsReadEachTime() {
        var saved = v3
        TmdbKey.savedKey = { saved }
        assertEquals(v3, TmdbKey.current())
        assertEquals("\"$v3\"", TmdbKey.forScrapers())
        saved = v4
        assertEquals(v4, TmdbKey.current())
        assertNull("a v4 token is not for scrapers", TmdbKey.forScrapers())
        saved = "not a key"
        assertNull(TmdbKey.current())
        assertNull(TmdbKey.forScrapers())
    }

    /** The interceptor adds the header on a Cloud hub call only, and never replaces one the request already has. */
    @Test fun theInterceptorAddsTheHeaderOnlyWhereItApplies() {
        TmdbKey.savedKey = { v3 }
        TmdbKey.cloudHosts = setOf("api.yumeiro.click")
        assertEquals(v3, sent("https://api.yumeiro.click/v1/hub/title"))
        assertNull(sent("https://api.yumeiro.click/v1/devices"))
        assertNull(sent("https://other.example/v1/hub/title"))
        assertNull(sent("http://api.yumeiro.click/v1/hub/title"))
        assertEquals("mine", sent("https://api.yumeiro.click/v1/hub/title", own = "mine"))
        TmdbKey.savedKey = { "" }
        assertNull("no key saved: unchanged", sent("https://api.yumeiro.click/v1/hub/title"))
    }

    /** The header a request left with; the last interceptor answers, so nothing reaches the network. */
    private fun sent(url: String, own: String? = null): String? {
        var header: String? = null
        val answer = Interceptor { chain ->
            header = chain.request().header(TmdbKey.HEADER)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(204).message("No Content")
                .body(ByteArray(0).toResponseBody()).build()
        }
        val client = OkHttpClient.Builder().addInterceptor(TmdbKey).addInterceptor(answer).build()
        val req = Request.Builder().url(url).apply { if (own != null) header(TmdbKey.HEADER, own) }.build()
        client.newCall(req).execute().close()
        return header
    }
}
