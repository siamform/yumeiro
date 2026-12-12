/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.ui.screens.online.YumixLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** r48 item 4: Yumix sections switch on/off from the logo's long press and the choice is kept. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YumixLayoutTest {
    @Test fun toggleHidesAndShowsAndIsSaved() {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>()
        YumixLayout.resetForTests()
        assertTrue(YumixLayout.shows(YumixLayout.hidden.value, "continue"))
        YumixLayout.toggle(c, "continue")
        assertFalse(YumixLayout.shows(YumixLayout.hidden.value, "continue"))
        assertEquals(setOf("continue"), c.getSharedPreferences("yumix_layout", 0).getStringSet("hidden_v1", null))
        YumixLayout.resetForTests(); YumixLayout.load(c)
        assertFalse("kept after restart", YumixLayout.shows(YumixLayout.hidden.value, "continue"))
        YumixLayout.toggle(c, "continue")
        assertTrue(YumixLayout.shows(YumixLayout.hidden.value, "continue"))
    }

    @Test fun everySectionKeyIsUnique() {
        val keys = YumixLayout.sections.map { it.first }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun askBumps() {
        YumixLayout.resetForTests(); YumixLayout.ask(); assertEquals(1, YumixLayout.asks.value)
    }
}
