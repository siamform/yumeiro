/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r50

import dev.asfakul.yumeiro.music.server.MusicServer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** r50 item 41: lossless music from the user's Subsonic-compatible server, the pure rules. */
class MusicServerTest {
    @Test fun tokenMatchesTheSubsonicSpecExample() {
        // The Subsonic API documentation's example: password "sesame", salt "c19b2d".
        assertEquals("26719a1196d2a940705a59634eb18eab", MusicServer.token("sesame", "c19b2d"))
    }

    @Test fun losslessTierAsksForTheOriginalFileAndOthersAreCapped() {
        assertEquals(listOf("format" to "raw"), MusicServer.streamParams(Int.MAX_VALUE))
        assertEquals(listOf("maxBitRate" to "256", "format" to "mp3"), MusicServer.streamParams(256))
        assertEquals(listOf("maxBitRate" to "96", "format" to "mp3"), MusicServer.streamParams(96))
    }

    @Test fun losslessFormatsAndLabels() {
        assertTrue(MusicServer.isLossless("flac", null))
        assertTrue(MusicServer.isLossless(null, "audio/flac"))
        assertTrue(MusicServer.isLossless("WAV", null))
        assertFalse(MusicServer.isLossless("mp3", "audio/mpeg"))
        assertFalse(MusicServer.isLossless("m4a", "audio/mp4"))
        assertEquals("FLAC · 24-bit / 96 kHz", MusicServer.label("flac", 2300, 24, 96_000))
        assertEquals("FLAC · 44.1 kHz", MusicServer.label("flac", 900, null, 44_100))
        assertEquals("MP3 · 320 kbps", MusicServer.label("mp3", 320, null, 44_100))
        assertEquals("", MusicServer.label(null, 320, null, null))
    }

    @Test fun addressIsNormalised() {
        assertEquals("http://192.168.1.5:4533", MusicServer.normalise("192.168.1.5:4533"))
        assertEquals("https://music.example.org", MusicServer.normalise(" https://music.example.org/rest/ "))
        assertEquals("http://nas.local:4533", MusicServer.normalise("http://nas.local:4533/"))
        assertNull(MusicServer.normalise("   "))
    }

    @Test fun songParsesAndBecomesAnUnsignedTrack() {
        val e = Json.parseToJsonElement("""{"id":"tr-1","title":"Sine","artist":"Yu","album":"Hi","duration":6,"coverArt":"al-1","suffix":"flac","contentType":"audio/flac","bitRate":2300,"size":516424,"bitDepth":24,"samplingRate":96000}""")
        val s = MusicServer.song(e)!!
        assertTrue(s.lossless)
        assertEquals("FLAC · 24-bit / 96 kHz", s.qualityLabel)
        val t = MusicServer.track(s)
        assertEquals("yusub:tr-1", t.uri)
        assertEquals("yusub:tr-1", t.id)
        assertEquals("yusub-art:al-1", t.albumArtUri)
        assertEquals(6_000L, t.durationMs)
        assertFalse("no credentials in the track", t.uri.contains("t=") || t.uri.contains("u="))
    }
}
