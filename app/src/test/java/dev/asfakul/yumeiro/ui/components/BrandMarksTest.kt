/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.components

import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.tracking.TrackerLists
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 22-Dec item 14: every tracker with a published mark resolves to a drawable that loads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrandMarksTest {
    @Test fun everyTrackerHasAMarkOrALogo() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        TrackerLists.Service.entries.forEach { s ->
            val key = s.name.lowercase()
            val id = BrandMarks.of(key)
            if (s == TrackerLists.Service.REFRACT) {
                assertNull("Refract has no vector mark", id)
                assertNotNull("Refract's logo loads", ContextCompat.getDrawable(ctx, BrandMarks.logo(key)!!))
            } else {
                assertNotNull("$key has no mark", id)
                assertNotNull("$key drawable does not load", ContextCompat.getDrawable(ctx, id!!))
            }
        }
        listOf("lastfm", "last.fm", "myanimelist", "tmdb").forEach { assertNotNull(it, BrandMarks.of(it)) }
        assertNull(BrandMarks.of("subdl"))
        // Owner 2026-12-23: SubDL's own logo (from Google's favicon service).
        assertNotNull(ContextCompat.getDrawable(ctx, BrandMarks.logo("SubDL")!!))
        assertNull(BrandMarks.logo("anilist"))
    }
}
