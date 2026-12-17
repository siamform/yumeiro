/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r53

import dev.asfakul.yumeiro.sources.lookup.StreamLookup
import dev.asfakul.yumeiro.tracking.Refract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** r53 item 10: the Refract tracker (https://getrefract.app/developers), its pure parts. */
class R53Item10Test {
    @Test fun onlyPersonalKeysAreAccepted() {
        assertTrue(Refract.looksLikeKey("rfk_abcdefghijklmnop"))
        assertTrue(Refract.looksLikeKey("  rfk_abcdefghijklmnop \n"))
        assertFalse(Refract.looksLikeKey("abcdefghijklmnop"))
        assertFalse(Refract.looksLikeKey("rfk_short"))
        assertFalse(Refract.looksLikeKey("rfk_abc def ghijklmnop"))
    }

    @Test fun memberNameIsTheDisplayNameElseTheUsername() {
        assertEquals("Mika", Refract.memberName("""{"username":"mika_k","display_name":"Mika"}"""))
        assertEquals("mika_k", Refract.memberName("""{"username":"mika_k","display_name":null}"""))
        assertNull(Refract.memberName("not json"))
    }

    @Test fun searchPathsFollowTheApi() {
        assertEquals("/v1/search/tmdb/603?type=movie", Refract.searchPath("tmdb", "603", null, null))
        assertEquals("/v1/search/tmdb/1399?type=episode&number=4&season=2", Refract.searchPath("tmdb", "1399", 2, 4))
        // No season known (anime numbering): the absolute number.
        assertEquals("/v1/search/imdb/tt0388629?type=episode&number=1100&numbering=absolute", Refract.searchPath("imdb", "tt0388629", null, 1100))
    }

    @Test fun searchAnswersGiveTheRefractPlace() {
        val movie = """{"data":[{"type":"movie","ids":{"refract":"mv_9","tmdb":603},"title":"The Matrix"}]}"""
        assertEquals("mv_9", Refract.parseSearch(movie)?.id)
        val episode = """{"data":[{"type":"episode","show":{"type":"show","ids":{"refract":"sh_4"}},"episode":{"season":2,"number":4}}]}"""
        val t = Refract.parseSearch(episode)!!
        assertEquals("sh_4", t.id); assertEquals(2, t.season); assertEquals(4, t.number)
        assertNull(Refract.parseSearch("""{"data":[]}"""))
        assertNull(Refract.parseSearch("""{"data":[{"type":"episode","show":{"ids":{}},"episode":{"season":1,"number":1}}]}"""))
    }

    @Test fun imdbFallbackNeedsTheSameTitleAndYear() {
        val hits = listOf(
            StreamLookup.Hit("movie", "tt0133093", "The Matrix", 1999, null),
            StreamLookup.Hit("movie", "tt0234215", "The Matrix Reloaded", 2003, null),
        )
        assertEquals("tt0133093", Refract.pickImdb(hits, "The Matrix", 1999))
        assertEquals("tt0133093", Refract.pickImdb(hits, "The Matrix", 2000))
        assertNull(Refract.pickImdb(hits, "The Matrix", 2010))
        assertNull(Refract.pickImdb(hits, "Totally Different Film", null))
    }
}
