/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.download

/**
 * Item 85 ("not locked: it disconnects and fails"): when a connection, segment or whole run tries again. Before,
 * a byte range gave up after 4 tries that brought nothing (0.8 + 1.6 + 2.4 s) and an HLS segment after 4
 * (0.5 … 4 s): any outage over ~5-8 s failed the whole file, and the worker turned only 3 such failures into a
 * retry, so a long (3 GB) download met its 4th Wi-Fi blip and failed for good.
 *
 * Now: exponential back-off 1, 2, 4, 8, 16, 30, 30 … s; a try that brought bytes resets the count; a connection
 * gives up only after [MAX_IDLE_TRIES] tries in a row with nothing (about 23 minutes without one byte).
 * Retried: network errors, timeouts, 408, 429 (Retry-After honoured, at most [CAP_MS]) and 5xx. Not retried: other
 * 4xx — they go up so the worker can fetch a fresh link (401/403/404/410) or report. Pure; R85DownloaderTest.
 */
object DownloadRetry {
    const val MAX_IDLE_TRIES = 50
    const val FIRST_MS = 1_000L
    const val CAP_MS = 30_000L

    /** Wait before try number [tries] (1-based) after [tries] tries in a row that brought nothing. */
    fun backoffMs(tries: Int, retryAfterMs: Long? = null): Long {
        val exp = if (tries <= 1) FIRST_MS else (FIRST_MS shl (tries - 1).coerceAtMost(5)).coerceAtMost(CAP_MS)
        return retryAfterMs?.coerceIn(FIRST_MS, CAP_MS) ?: exp
    }

    /** An HTTP answer worth asking again (the host is busy or broken for a moment). */
    fun transient(code: Int): Boolean = code == 408 || code == 429 || code in 500..599

    /** `Retry-After: <seconds>` in ms (the HTTP-date form is treated as unknown). */
    fun retryAfterMs(header: String?): Long? = header?.trim()?.toLongOrNull()?.takeIf { it >= 0 }?.times(1_000)

    /** Worker level: how many whole-run retries a download gets for a network error (each after the engine's own). */
    const val MAX_RUN_RETRIES = 20

    /** A connection error a range must not retry: refused ranges, a 4xx (stale link) or ranges lost (restart whole). */
    fun stopsAtOnce(e: java.io.IOException): Boolean = e is Segmented.Refused || e is HttpStatus || e is RangesLost
}

/** Item 85: the host stopped serving byte ranges in the middle of a segmented download (answered 200). */
internal class RangesLost : java.io.IOException("The host stopped serving parts of the file")

/** Item 85: a busy or failing host (408 / 429 / 5xx); retried with back-off. */
internal class Busy(val code: Int, val retryAfterMs: Long?) : java.io.IOException("HTTP $code")
