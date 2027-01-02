/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.theme

import android.content.Context

/**
 * Restructure P2-21a (rebuild features/ui.md P2-21): what the theme needs from the app, set once by
 * `MTApplication.onCreate` before any activity or screen, as the P2-16 / P2-19 hooks. With these the theme files no
 * longer name `:app` code, so they can move to `:core-android-design-system` (P2-21b).
 *
 * Unset (a test without the app): nothing extra loads, the phone layout, no crash report.
 */
object ThemeHooks {
    /** Run when the palette first resolves for a context (the app loads its provider-logo settings there). */
    @Volatile var onPaletteInit: (Context) -> Unit = {}

    /**
     * True in the TV app (`Edition.isTv`): it starts with standard corners and text ([UiScale]). P2-23d-2: also keeps
     * the readers' rotation as the TV has it and hides its choice (`ReaderRotation`).
     */
    @Volatile var isTvEdition: () -> Boolean = { false }

    /** A handled error worth a crash report (`CrashLog.nonFatal`): the backdrop photo import. */
    @Volatile var nonFatal: (String, Throwable) -> Unit = { _, _ -> }
}
