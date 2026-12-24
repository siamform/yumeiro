/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online.download

import java.io.File
import java.io.FileInputStream

/**
 * r72 item 42: a source plugin's extractor can hand over a site's address instead of the video's (seen on a real
 * phone: Mp4Upload gave "https://www.mp4upload.com"). The download then saved that web page as an .mp4 and called
 * it done; the file had no picture and no sound. A saved file that is a web page is now refused.
 */
object WebPageCheck {
    private val MARKS = listOf("<!doctype html", "<html", "<head", "<body", "<script", "<meta", "<title")

    /** True when [f] starts (after a BOM and white space) like an HTML page. Media never starts with '<'. */
    fun isWebPage(f: File): Boolean = runCatching {
        val b = ByteArray(512)
        val n = FileInputStream(f).use { it.read(b) }
        if (n <= 0) return@runCatching false
        val text = String(b, 0, n, Charsets.ISO_8859_1).removePrefix("\u00EF\u00BB\u00BF").trimStart().lowercase()
        MARKS.any { text.startsWith(it) }
    }.getOrDefault(false)
}
