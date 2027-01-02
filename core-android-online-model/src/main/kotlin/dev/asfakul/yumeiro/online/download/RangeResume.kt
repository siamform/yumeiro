/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.download

/** R16 (G8): what to do with the answer to a `Range: bytes=have-` request. */
object RangeResume {
    enum class Action { APPEND, RESTART, COMPLETE }

    /** [knownTotal]: the size the saved part was started for (r48 item 16), null when not recorded. */
    fun decide(have: Long, code: Int, contentRange: String?, knownTotal: Long? = null): Action {
        val cr = contentRange?.trim()?.lowercase()?.removePrefix("bytes")?.trim()
        val crTotal = cr?.substringAfter('/', "")?.trim()?.toLongOrNull()
        // r48 item 16: a link to a file of another size (another file) never gets appended to the part.
        if (knownTotal != null && knownTotal > 0 && crTotal != null && crTotal != knownTotal) return Action.RESTART
        return when (code) {
            // "bytes */12345": the server's full size; equal to what we have means the file is complete.
            416 -> if (cr?.substringAfter('/', "")?.toLongOrNull() == have) Action.COMPLETE else Action.RESTART
            // "bytes 500-999/1000": append only if it starts where the .part ends.
            206 -> {
                if (cr == null) return Action.APPEND
                val start = cr.substringBefore('-', "").trim().toLongOrNull()
                if (start == null || start == have) Action.APPEND else Action.RESTART
            }
            else -> Action.APPEND
        }
    }
}
