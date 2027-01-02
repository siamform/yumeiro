/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.servers

/**
 * SO-17 (prompt 031): the parts of [SmbProxy] that decide what is served. Pure, unit-tested.
 *  - `Range: bytes=-N` (the last N bytes, which players use to read an index at the end of a file) used to be read as
 *    `0-N`, so the start of the file came back instead. A start past the end now answers 416, as HTTP says.
 *  - A path with a `..` part could step out of the folder set in `smb://host/share/folder`.
 */
internal object SmbRange {
    sealed interface Pick {
        /** No usable Range header: the whole file, 200. */
        data object Whole : Pick

        /** Bytes [start]..[end] (both included), 206. */
        data class Part(val start: Long, val end: Long) : Pick

        /** The range starts past the end of the file, 416. */
        data object Unsatisfiable : Pick
    }

    /** What to serve for [header] from a file of [size] bytes. A header that doesn't parse is ignored (RFC 9110). */
    fun parse(header: String?, size: Long): Pick {
        val first = header?.trim()?.takeIf { it.startsWith("bytes=", ignoreCase = true) }
            ?.substringAfter('=')?.substringBefore(',')?.trim()
        val dash = first?.indexOf('-') ?: -1
        return when {
            first == null || dash < 0 || size <= 0 -> Pick.Whole
            first.substring(0, dash).isBlank() -> suffix(first.substring(dash + 1).trim().toLongOrNull(), size)
            else -> span(first.substring(0, dash).trim().toLongOrNull(), first.substring(dash + 1).trim(), size)
        }
    }

    private fun suffix(n: Long?, size: Long): Pick = when {
        n == null -> Pick.Whole
        n <= 0 -> Pick.Unsatisfiable
        else -> Pick.Part((size - n).coerceAtLeast(0L), size - 1)
    }

    private fun span(start: Long?, to: String, size: Long): Pick {
        val end = if (to.isEmpty()) size - 1 else to.toLongOrNull()?.coerceAtMost(size - 1)
        return when {
            start == null || start < 0 -> Pick.Whole
            start >= size -> Pick.Unsatisfiable
            end == null || end < start -> Pick.Whole
            else -> Pick.Part(start, end)
        }
    }

    /** False for a path with a `..` part (either slash), which could leave the folder the server was added with. */
    fun safePath(path: String): Boolean = path.replace('\\', '/').split('/').none { it.trim() == ".." }
}
