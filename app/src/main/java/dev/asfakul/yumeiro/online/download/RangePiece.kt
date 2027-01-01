/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.download

import okhttp3.Response
import okio.BufferedSource
import java.io.EOFException
import java.io.IOException

/**
 * BUG-024: one reader for a piece of a byte-range stream (HLS `#EXT-X-BYTERANGE`, DASH indexed segments), shared by
 * [HlsDownloader] and [ForceGrab]. Before, `HlsDownloader` read the whole body before it checked for 206, and
 * `ForceGrab` never checked the code, so a host that ignores `Range` and answers 200 with the whole film put the whole
 * film in memory for every piece (ForceGrab also wrote it to the file as the piece). Now at most one piece is held:
 * on 200 the reader skips to the piece in the stream and reads only the piece; the rest is never read.
 */
internal object RangePiece {
    /** The `Range` value for [start] / [length] (`length <= 0` = to the end); null = the whole resource. */
    fun header(start: Long, length: Long): String? = when {
        length > 0 && start >= 0 -> "bytes=$start-${start + length - 1}"
        start > 0 -> "bytes=$start-"
        else -> null
    }

    /** The piece [start] / [length] of [r] (asked with [header]); the whole body when no range was asked. */
    fun read(r: Response, start: Long, length: Long): ByteArray {
        if (!r.isSuccessful) throw HttpStatus(r.code)
        val source = r.body.source()
        return when {
            header(start, length) == null -> source.readByteArray()
            r.code == HTTP_PARTIAL -> partial(source, r.header("Content-Range"), start, length)
            else -> cut(source, start, length)
        }
    }

    /** A 206 answer: it must start where it was asked to; at most [length] bytes are read. */
    private fun partial(source: BufferedSource, contentRange: String?, start: Long, length: Long): ByteArray {
        val from = contentRange?.substringAfter("bytes ", "")?.substringBefore('-')?.trim()?.toLongOrNull()
        if (from != null && from != start) throw IOException("Part starts at $from, asked for $start")
        return if (length > 0) upTo(source, length) else source.readByteArray()
    }

    /** The host ignored Range and sends the whole file: skip to the piece and read only the piece. */
    private fun cut(source: BufferedSource, start: Long, length: Long): ByteArray {
        val there = try { source.skip(start); length <= 0 || source.request(length) } catch (_: EOFException) { false }
        if (!there) throw IOException("Byte range $start+$length is past the end")
        return if (length <= 0) source.readByteArray() else source.readByteArray(length)
    }

    /** At most [length] bytes (a shorter answer is returned as it came, as before). */
    private fun upTo(source: BufferedSource, length: Long): ByteArray {
        source.request(length)
        return source.readByteArray(minOf(length, source.buffer.size))
    }

    private const val HTTP_PARTIAL = 206
}
