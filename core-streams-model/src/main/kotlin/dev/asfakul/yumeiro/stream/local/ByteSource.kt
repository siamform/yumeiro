/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream.local

import java.io.IOException

/**
 * Bytes that are still arriving (a Telegram file TDLib downloads, a torrent's pieces). [read] blocks until bytes at
 * [position] exist, returns -1 at the end and throws [IOException] when they won't come (timeout, closed, removed).
 */
interface ByteSource {
    /** Total size in bytes; must be known (Telegram and torrents both know it up front). */
    val length: Long
    val mimeType: String
    fun read(position: Long, buffer: ByteArray, offset: Int, count: Int): Int
    /** The player left this position (seek, close): stop fetching for it. Optional. */
    fun release(position: Long) {}
    /**
     * R28-05: a new connection starts at [start] on the calling thread. Sources that can fetch only one place at a
     * time (TDLib) let the newest connection steer and stop older, abandoned ones from pulling the download back.
     */
    fun begin(start: Long) {}
}
