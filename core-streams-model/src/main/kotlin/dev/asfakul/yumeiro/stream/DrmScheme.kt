/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

// Restructure P2-24b: moved unchanged from :app's stream/StreamModels.kt (same package, so no caller changed an import).
// StreamRequest saves the name (`"drm"`, read back with valueOf), so the names must not change.
enum class DrmScheme(val label: String) { NONE("None"), WIDEVINE("Widevine"), CLEARKEY("ClearKey") }
