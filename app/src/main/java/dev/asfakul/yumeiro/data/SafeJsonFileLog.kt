/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.data

import dev.asfakul.yumeiro.diagnostics.DiagLog

/**
 * Restructure P2-8: the two logs [SafeJsonFile] wrote to before it moved to `:core-storage`. Set as
 * [SafeJsonFile.logger] in `MTApplication.onCreate`. Each log is tried on its own, so one failing never stops the other.
 */
internal object SafeJsonFileLog {
    private const val TAG = "SafeJsonFile"

    fun write(line: String) {
        runCatching { android.util.Log.w(TAG, line) }
        runCatching { DiagLog.log(DiagLog.Cat.STORAGE, "saved file", line, key = line.take(60)) }
    }
}
