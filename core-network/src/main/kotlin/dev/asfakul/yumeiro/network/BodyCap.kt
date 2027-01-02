/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import okhttp3.ResponseBody
import okio.BufferedSource
import okio.ByteString.Companion.decodeHex
import okio.Options
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.Charset

/**
 * Size caps for HTTP answers (SO-15, SO-38, ON-12). `body.string()` and `body.bytes()` read an answer of any size into
 * memory, so one wrong or hostile host can use up a 2 GB phone. These read at most the cap and fail with
 * [BodyTooLarge] when the answer is bigger, so the caller's usual error path runs. Nothing is read past the cap + 1.
 */
object BodyCap {
    /** JSON, HTML, XML, playlists and other text answers. */
    const val TEXT: Long = 8L * 1024 * 1024

    /** One image (a cover, a poster or one manga page; long webtoon strips can be several MB). */
    const val IMAGE: Long = 32L * 1024 * 1024

    /** Thrown when an answer is bigger than its cap. */
    class BodyTooLarge(val limit: Long) : IOException("Answer too large (over ${limit / MB} MB)")

    private const val MB = 1024L * 1024

    /** UTF-8, UTF-16 BE/LE and UTF-32 BE/LE byte-order marks, in the order OkHttp's `string()` checks them. */
    private val BOMS = Options.of(
        "efbbbf".decodeHex(),
        "feff".decodeHex(),
        "fffe0000".decodeHex(),
        "fffe".decodeHex(),
        "0000feff".decodeHex(),
    )
    private val BOM_CHARSETS: List<Charset> = listOf(
        Charsets.UTF_8,
        Charsets.UTF_16BE,
        Charset.forName("UTF-32LE"),
        Charsets.UTF_16LE,
        Charset.forName("UTF-32BE"),
    )

    /** Buffers the whole answer if it is at most [limit] bytes; throws [BodyTooLarge] otherwise. */
    internal fun buffered(body: ResponseBody, limit: Long): BufferedSource {
        require(limit >= 0) { "limit must be >= 0" }
        val source = body.source()
        if (source.request(limit + 1)) throw BodyTooLarge(limit)
        return source
    }

    /** The text the way OkHttp's `string()` decodes it (byte-order mark, then the declared charset, then UTF-8). */
    internal fun decode(source: BufferedSource, declared: Charset?): String {
        val bom = source.select(BOMS)
        val charset = if (bom >= 0) BOM_CHARSETS[bom] else declared ?: Charsets.UTF_8
        return source.readString(charset)
    }
}

/** `bytes()` with a cap: the whole answer, or [BodyCap.BodyTooLarge] when it is over [limit] bytes. */
fun ResponseBody.bytesAtMost(limit: Long): ByteArray = BodyCap.buffered(this, limit).readByteArray()

/** `string()` with a cap: the whole answer as text, or [BodyCap.BodyTooLarge] when it is over [limit] bytes. */
fun ResponseBody.stringAtMost(limit: Long = BodyCap.TEXT): String =
    BodyCap.decode(BodyCap.buffered(this, limit), contentType()?.charset())

/**
 * `readBytes()` with a cap (ON-12, for `HttpURLConnection` streams): the whole stream, or [BodyCap.BodyTooLarge] when
 * it has more than [limit] bytes. Reads at most [limit] + 1 bytes.
 */
fun InputStream.bytesAtMost(limit: Int): ByteArray {
    require(limit >= 0 && limit < Int.MAX_VALUE) { "limit must be in 0 until Int.MAX_VALUE" }
    val bytes = readAtMost(limit + 1)
    if (bytes.size > limit) throw BodyCap.BodyTooLarge(limit.toLong())
    return bytes
}

/**
 * `copyTo` with a cap (SO-21): copies the stream to [out] and throws [BodyCap.BodyTooLarge] as soon as more than [limit]
 * bytes arrive, so a download to a file stops instead of filling the disk. Returns the bytes copied.
 */
fun InputStream.copyAtMost(out: OutputStream, limit: Long): Long {
    require(limit >= 0) { "limit must be >= 0" }
    val buf = ByteArray(COPY_BUFFER)
    var total = 0L
    while (true) {
        val n = read(buf)
        if (n < 0) return total
        total += n
        if (total > limit) throw BodyCap.BodyTooLarge(limit)
        out.write(buf, 0, n)
    }
}

private const val COPY_BUFFER = 64 * 1024
