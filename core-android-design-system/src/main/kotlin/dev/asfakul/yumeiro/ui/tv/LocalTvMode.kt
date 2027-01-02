/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.tv

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * True while the ten-foot layout is active (left rail, larger focus cues, remote keys).
 *
 * Restructure P2-21a: its own file (was the end of TvMode.kt, same package and name), because the theme reads it
 * (`MTPlayerTheme`'s focus lift) and it moves with the theme to `:core-android-design-system` (P2-21b); `TvMode`'s
 * detection stays in the app shell.
 */
val LocalTvMode = staticCompositionLocalOf { false }
