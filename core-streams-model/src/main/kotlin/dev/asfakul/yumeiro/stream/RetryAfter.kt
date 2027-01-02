/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

/** `Retry-After` header: delay in seconds or an HTTP date (RFC 9110 §10.2.3). */
object RetryAfter {
    fun parseSeconds(value: String, now: Long = System.currentTimeMillis()): Long? {
        val v = value.trim()
        v.toLongOrNull()?.let { return it.coerceAtLeast(0) }
        return runCatching {
            val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
            ((fmt.parse(v)!!.time - now) / 1000).coerceAtLeast(0)
        }.getOrNull()
    }

    fun fromHeaders(headers: Map<out String?, List<String>>?): Long? =
        headers?.entries?.firstOrNull { it.key.equals("Retry-After", ignoreCase = true) }?.value?.firstOrNull()?.let(::parseSeconds)
}
