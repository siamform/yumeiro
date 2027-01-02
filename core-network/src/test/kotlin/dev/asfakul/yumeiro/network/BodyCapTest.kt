/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SO-15 / SO-38 / ON-12: capped reads decode like OkHttp's `string()` and stop at the cap. */
class BodyCapTest {
    private val text = "héllo wörld ✓"

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun textIsDecodedLikeOkHttp() {
        val cases = listOf(
            text.toByteArray(Charsets.UTF_8) to null,
            hex("efbbbf") + text.toByteArray(Charsets.UTF_8) to null,
            hex("feff") + text.toByteArray(Charsets.UTF_16BE) to null,
            hex("fffe") + text.toByteArray(Charsets.UTF_16LE) to null,
            hex("fffe0000") + text.toByteArray(charset("UTF-32LE")) to null,
            hex("0000feff") + text.toByteArray(charset("UTF-32BE")) to null,
            "héllo".toByteArray(Charsets.ISO_8859_1) to "text/plain; charset=ISO-8859-1",
            ByteArray(0) to null,
        )
        for ((bytes, type) in cases) {
            val media = type?.toMediaType()
            assertEquals(bytes.toResponseBody(media).string(), bytes.toResponseBody(media).stringAtMost(100))
        }
    }

    @Test fun answersUpToTheCapAreWhole() {
        val hundred = ByteArray(100) { 65 }
        assertArrayEquals(hundred, hundred.toResponseBody(null).bytesAtMost(100))
        assertEquals("A".repeat(100), hundred.toResponseBody(null).stringAtMost(100))
        assertEquals(0, ByteArray(0).toResponseBody(null).bytesAtMost(0).size)
    }

    @Test fun biggerAnswersFail() {
        val big = ByteArray(101) { 65 }
        val bytes = runCatching { big.toResponseBody(null).bytesAtMost(100) }.exceptionOrNull()
        assertTrue(bytes is BodyCap.BodyTooLarge)
        assertTrue(bytes is java.io.IOException)
        assertTrue(runCatching { big.toResponseBody(null).stringAtMost(100) }.exceptionOrNull() is BodyCap.BodyTooLarge)
        assertEquals("Answer too large (over 8 MB)", BodyCap.BodyTooLarge(BodyCap.TEXT).message)
    }

    @Test fun copiesStopPastTheCap() {
        val out = java.io.ByteArrayOutputStream()
        assertEquals(100L, java.io.ByteArrayInputStream(ByteArray(100) { 7 }).copyAtMost(out, 100))
        assertEquals(100, out.size())
        val over = runCatching { java.io.ByteArrayInputStream(ByteArray(200_000)).copyAtMost(java.io.ByteArrayOutputStream(), 100_000) }
        assertTrue(over.exceptionOrNull() is BodyCap.BodyTooLarge)
    }

    @Test fun streamsStopPastTheCap() {
        assertEquals(100, java.io.ByteArrayInputStream(ByteArray(100)).bytesAtMost(100).size)
        assertTrue(runCatching { java.io.ByteArrayInputStream(ByteArray(101)).bytesAtMost(100) }.exceptionOrNull() is BodyCap.BodyTooLarge)
    }
}
