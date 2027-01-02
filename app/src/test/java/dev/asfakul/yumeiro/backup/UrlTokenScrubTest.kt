/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** SO-16: a backup without a password takes home-server tokens out of saved links, and only those. */
class UrlTokenScrubTest {
    private val bases = listOf("http://10.0.0.2:8096", "http://10.0.0.3:32400")

    @Test fun removesTokensFromSavedServerLinks() {
        assertEquals("""{"poster":"http://10.0.0.2:8096/Items/1/Images/Primary?maxHeight=600&quality=85"}""",
            UrlTokenScrub.scrub("""{"poster":"http://10.0.0.2:8096/Items/1/Images/Primary?maxHeight=600&quality=85&ApiKey=abc"}""", bases))
        assertEquals("""["http://10.0.0.3:32400/photo/:/transcode?width=400"]""",
            UrlTokenScrub.scrub("""["http://10.0.0.3:32400/photo/:/transcode?X-Plex-Token=abc&width=400"]""", bases))
        // Android's org.json escapes "/".
        assertEquals("""{"p":"http:\/\/10.0.0.2:8096\/Videos\/1\/stream"}""",
            UrlTokenScrub.scrub("""{"p":"http:\/\/10.0.0.2:8096\/Videos\/1\/stream?api_key=abc"}""", bases))
    }

    @Test fun keepsOtherLinks() {
        val addon = """{"url":"https://addon.example/manifest.json?api_key=mine","p":"http://10.0.0.2:8096/Items/1/Images/Primary"}"""
        assertEquals(addon, UrlTokenScrub.scrub(addon, bases))
        val plain = "no links here"
        assertSame(plain, UrlTokenScrub.scrub(plain, bases))
        val s = "http://10.0.0.2:8096/Items/1?ApiKey=abc"
        assertSame(s, UrlTokenScrub.scrub(s, emptyList()))
    }

    @Test fun cleanKeepsTheRestOfTheQuery() {
        assertEquals("http://h/a?x=1&y=2", UrlTokenScrub.clean("http://h/a?x=1&ApiKey=t&y=2"))
        assertEquals("http://h/a#frag", UrlTokenScrub.clean("http://h/a?api_key=t#frag"))
        assertEquals("http://h/a?ApiKeyX=1", UrlTokenScrub.clean("http://h/a?ApiKeyX=1"))
    }
}
