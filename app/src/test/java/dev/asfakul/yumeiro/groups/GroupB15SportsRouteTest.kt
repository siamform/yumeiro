/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.groups

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * B15: Sports has its own route and bottom-bar shortcut. Split from GroupB15SportsTest in restructure P2-17: the rest
 * moved to :feature-sports with the code; this one reads the app's navigation, so it stays in :app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GroupB15SportsRouteTest {
    @Test fun sportsHasItsOwnRouteAndLightsItsOwnShortcut() {
        val nav = dev.asfakul.yumeiro.ui.navigation.NavActive
        val route = dev.asfakul.yumeiro.ui.navigation.Screen.Sports.route
        val st = dev.asfakul.yumeiro.ui.navigation.NavActive.State(route, "live", "device")
        assertTrue(nav.matches("shortcut:sports", st))
        assertFalse("Live TV is not lit on Sports", nav.matches("shortcut:live", st))
        assertEquals("shortcut:sports", nav.active(st, null, "videos", listOf("home", "videos", "shortcut:live", "shortcut:sports")))
        assertEquals(dev.asfakul.yumeiro.ui.navigation.NavPrefs.Shortcut.SPORTS, dev.asfakul.yumeiro.ui.navigation.NavPrefs.Shortcut.of("sports"))
        assertFalse(nav.isImmersive(route))
    }
}
