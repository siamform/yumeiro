/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.performance

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/**
 * Restructure Phase 1 (rebuild ADR-0008): reads [DeviceFacts] from the system. The heap class comes from
 * `ActivityManager.getMemoryClass()` (not total RAM). Whether this is the TV app is the caller's fact (the build
 * flavor), not guessed here.
 */
object DeviceFactsReader {
    /** Heap class used when the system service is missing (treated as Low, the careful side). */
    const val UNKNOWN_MEMORY_CLASS_MB = 0

    fun read(context: Context, isTv: Boolean): DeviceFacts {
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return DeviceFacts(
            memoryClassMb = am?.memoryClass ?: UNKNOWN_MEMORY_CLASS_MB,
            cores = Runtime.getRuntime().availableProcessors(),
            sdkInt = Build.VERSION.SDK_INT,
            isTv = isTv,
        )
    }
}
