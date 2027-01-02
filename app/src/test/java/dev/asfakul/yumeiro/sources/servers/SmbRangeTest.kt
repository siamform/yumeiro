/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.servers

import dev.asfakul.yumeiro.sources.servers.SmbRange.Pick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SO-17 (prompt 031): what the SMB proxy serves for a Range header, and which paths it opens. */
class SmbRangeTest {
    private val size = 1000L

    @Test fun theLastBytesAreTheEndOfTheFile() {
        // Old code: "bytes=-100" was read as 0-100, so the start of the file came back.
        assertEquals(Pick.Part(900, 999), SmbRange.parse("bytes=-100", size))
        assertEquals("more than the file: all of it", Pick.Part(0, 999), SmbRange.parse("bytes=-5000", size))
    }

    @Test fun ordinaryRanges() {
        assertEquals(Pick.Part(0, 999), SmbRange.parse("bytes=0-", size))
        assertEquals(Pick.Part(100, 199), SmbRange.parse("bytes=100-199", size))
        assertEquals("the end is capped", Pick.Part(500, 999), SmbRange.parse("bytes=500-99999", size))
        assertEquals("only the first of several", Pick.Part(0, 9), SmbRange.parse("bytes=0-9, 20-29", size))
        assertEquals("case and spaces", Pick.Part(5, 9), SmbRange.parse(" Bytes= 5 - 9 ", size))
    }

    @Test fun pastTheEndIsUnsatisfiable() {
        assertEquals(Pick.Unsatisfiable, SmbRange.parse("bytes=1000-", size))
        assertEquals(Pick.Unsatisfiable, SmbRange.parse("bytes=5000-6000", size))
        assertEquals(Pick.Unsatisfiable, SmbRange.parse("bytes=-0", size))
    }

    @Test fun aHeaderThatDoesNotParseIsIgnored() {
        listOf(null, "", "items=0-5", "bytes=abc", "bytes=5", "bytes=9-3", "bytes=x-5", "bytes=-y").forEach {
            assertEquals(it.toString(), Pick.Whole, SmbRange.parse(it, size))
        }
        assertEquals("an empty file is served whole", Pick.Whole, SmbRange.parse("bytes=0-", 0))
    }

    @Test fun pathsThatLeaveTheFolderAreRefused() {
        listOf("..", "../secret.mkv", "Movies/../../x", "Movies\\..\\x", "a/ .. /b").forEach { assertFalse(it, SmbRange.safePath(it)) }
        listOf("", "Movies/Film.mkv", "Movies/Film..Part 2.mkv", "...", "a/.b").forEach { assertTrue(it, SmbRange.safePath(it)) }
    }
}
