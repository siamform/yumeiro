/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.stremio

import com.lagradost.cloudstream3.utils.ExtractorLinkType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BUG-018 (prompt 031): a Stremio catalog title's links. Old code: one `streams` entry that is not an object threw
 * (`jsonObject`) and failed the links of every add-on, and a `file:` / `content:` / `intent:` url reached the player.
 */
class StremioLinkRulesTest {
    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun badEntriesAreSkippedAndOnlyWebLinksAndBuiltMagnetsStay() {
        val res = obj(
            """{"streams":[
              "oops", 7, null, [],
              {"url":"file:///sdcard/x.mp4","name":"F"},
              {"url":"content://media/1","name":"C"},
              {"url":"intent://x#Intent;end","name":"I"},
              {"url":"magnet:?xt=urn:btih:abc","name":"M"},
              {"url":"  https://cdn.example/v/index.m3u8  ","name":"HLS 1080p","behaviorHints":{"proxyHeaders":{"request":{"Referer":"https://r.example/"}}},
               "subtitles":["x", {"url":"file:///s.srt","lang":"en"}, {"url":"https://s.example/a.vtt","lang":"bn"}, {"url":"http://s.example/b.srt"}]},
              {"url":"http://cdn.example/m.mpd","title":"4K HDR"},
              {"infoHash":"0123456789abcdef0123456789abcdef01234567","title":"Torrent\nline 2","sources":["tracker:udp://t.example:80","dht:x"],"fileIdx":2},
              {"name":"nothing"}
            ]}""",
        )
        val links = StremioLinkRules.streams("Addon", res)
        assertEquals(3, links.size)
        val hls = links[0]
        assertEquals("https://cdn.example/v/index.m3u8", hls.url)
        assertEquals(ExtractorLinkType.M3U8, hls.type)
        assertEquals(1080, hls.quality)
        assertEquals(mapOf("Referer" to "https://r.example/"), hls.headers)
        assertEquals(listOf("bn" to "https://s.example/a.vtt", "Unknown" to "http://s.example/b.srt"), hls.subtitles)
        assertEquals(ExtractorLinkType.DASH, links[1].type)
        assertEquals(2160, links[1].quality)
        assertEquals("4K HDR", links[1].label)
        val magnet = links[2]
        assertEquals(ExtractorLinkType.MAGNET, magnet.type)
        assertTrue(magnet.url, magnet.url.startsWith("magnet:?xt=urn:btih:0123456789abcdef"))
        assertTrue("the add-on's trackers go with it", "t.example" in magnet.url)
    }

    @Test fun noAnswerOrNoArrayGivesNothing() {
        assertEquals(emptyList<StremioLinkRules.Link>(), StremioLinkRules.streams("A", null))
        assertEquals(emptyList<StremioLinkRules.Link>(), StremioLinkRules.streams("A", obj("""{"streams":"x"}""")))
        assertEquals(emptyList<Pair<String, String>>(), StremioLinkRules.subtitles(obj("""{"subtitles":{}}""")["subtitles"]))
    }

    @Test fun catalogAndEpisodeListsSkipEntriesThatAreNotObjects() {
        val metas = StremioLinkRules.objects(obj("""{"metas":[1, {"id":"tt1"}, "x", {"id":"tt2"}]}""")["metas"])
        assertEquals(listOf("tt1", "tt2"), metas.map { it["id"].toString().trim('"') })
    }
}
