/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ST-03 (prompt 031): recent live channels are saved with [StreamRequest.toJson]. The guide id, country and genre were
 * not written, so after a restart the TV guide matched the channel by name only and the country / genre were gone.
 * Side subtitles, audio tracks and DRM key parameters stay unsaved on purpose (short-lived extension data).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreamRequestJsonTest {
    private val channel = StreamRequest(
        url = "https://cdn.example/live/bd1.m3u8", title = "Channel One", tvgId = "ChannelOne.bd@SD", country = "BD",
        genre = "News", subtitles = listOf(StreamSubtitle(url = "https://cdn.example/s.vtt", label = "English")),
        audioTracks = listOf(StreamAudio(url = "https://cdn.example/a.m4a")),
        drmKeyRequestParameters = mapOf("k" to "v"),
    )

    @Test fun aLiveChannelKeepsItsGuideIdCountryAndGenre() {
        val back = StreamRequest.listFromJson(StreamRequest.listToJson(listOf(channel))).single()
        assertEquals("ChannelOne.bd@SD", back.tvgId)
        assertEquals("BD", back.country)
        assertEquals("News", back.genre)
        assertEquals(channel.url, back.url)
        assertEquals(channel.title, back.title)
    }

    @Test fun shortLivedExtensionDataIsStillNotSaved() {
        val back = StreamRequest.fromJson(channel.toJson())
        assertTrue(back.subtitles.isEmpty())
        assertTrue(back.audioTracks.isEmpty())
        assertTrue(back.drmKeyRequestParameters.isEmpty())
    }

    @Test fun anOlderEntryWithoutTheFieldsStillLoads() {
        val old = StreamRequest(url = "https://cdn.example/old.m3u8").toJson().apply { remove("tvg"); remove("country"); remove("genre") }
        val back = StreamRequest.fromJson(old)
        assertNull(back.tvgId); assertNull(back.country); assertNull(back.genre)
        assertFalse(channel.toJson().has("subtitles"))
    }
}
