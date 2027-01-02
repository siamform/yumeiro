/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.components

/**
 * Restructure P2-23c-1 (rebuild features/ui.md P2-23): what [YuSheet] needs from the app, set once by
 * `MTApplication.onCreate` next to `ThemeHooks` / `MotionHooks`. With these the sheet no longer names `:app` code, so
 * it can move to `:core-android-design-system` (P2-23c-2).
 *
 * r48: extension message cards wait while a sheet is open; the app sets these to `ExtensionPopups.sheetOpened` /
 * `sheetClosed`. Unset (a test without the app): nothing happens.
 */
object SheetHooks {
    /** A sheet appeared (called once per sheet, when it enters the composition). */
    @Volatile var onOpened: () -> Unit = {}

    /** That sheet left the composition. */
    @Volatile var onClosed: () -> Unit = {}
}
