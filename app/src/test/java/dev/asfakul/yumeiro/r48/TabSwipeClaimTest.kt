/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.ui.components.TabSwipe
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** r48 item 31: who keeps a drag on tab content. Before the fix any consumed drag (also a vertical list's) dropped the swipe. */
class TabSwipeClaimTest {
    @Test fun aVerticalListDoesNotEatASidewaysSwipe() = assertFalse(TabSwipe.claimedByChild(consumed = true, horizontal = false, vertical = true))
    @Test fun aSidewaysRowKeepsItsDrag() = assertTrue(TabSwipe.claimedByChild(consumed = true, horizontal = true, vertical = false))
    @Test fun aSliderKeepsItsDrag() = assertTrue(TabSwipe.claimedByChild(consumed = true, horizontal = false, vertical = false))
    @Test fun nothingBelowLeavesItToTheTabs() = assertFalse(TabSwipe.claimedByChild(consumed = false, horizontal = false, vertical = false))
}
