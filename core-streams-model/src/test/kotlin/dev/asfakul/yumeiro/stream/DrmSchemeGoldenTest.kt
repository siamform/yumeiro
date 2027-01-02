/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

import org.junit.Assert.assertEquals
import org.junit.Test

/** Restructure P2-24b: the names are saved in users' stream history and playlists (`"drm"`), so they are pinned. */
class DrmSchemeGoldenTest {
    @Test fun namesOrderAndLabelsAreUnchanged() {
        assertEquals(listOf("NONE", "WIDEVINE", "CLEARKEY"), DrmScheme.entries.map { it.name })
        assertEquals(listOf("None", "Widevine", "ClearKey"), DrmScheme.entries.map { it.label })
    }

    @Test fun aSavedNameReadsBack() {
        DrmScheme.entries.forEach { assertEquals(it, DrmScheme.valueOf(it.name)) }
    }
}
