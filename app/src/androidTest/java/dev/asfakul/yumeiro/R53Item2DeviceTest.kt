/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.ui.navigation.NavPrefs
import dev.asfakul.yumeiro.ui.navigation.Screen
import dev.asfakul.yumeiro.ui.screens.online.YumixDeck
import dev.asfakul.yumeiro.ui.screens.online.YumixDeckPrefs
import dev.asfakul.yumeiro.ui.screens.online.YumixLayout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * r53 item 2: "Disabled Yumix cards still in the nav bar". Every way the app offers to switch Yumix cards off is
 * used here, then the bar / TV rail and the Yumix page are read: whatever is still shown is the defect.
 *  a. Settings › Personalize › Yumix cards: every card off → no card hand on Yumix.
 *  b. Yumix layout (long press on the logo): "Yumix cards" off → no card hand.
 *  c. Settings › Navigation bar: Yumix off the bar → no Yumix link in the bar / rail.
 */
@RunWith(AndroidJUnit4::class)
class R53Item2DeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun log(s: String) = Log.i("YuR53Item2", s)
    private fun has(tag: String) = runCatching { rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)

    @Before fun setUp() {
        FirstRun.toTabs(rule)
        FirstRun.dismissPrompts(rule)
        YumixDeckPrefs.init(ctx)
        YumixLayout.load(ctx)
        NavPrefs.init(ctx)
    }

    @After fun tearDown() {
        YumixDeck.Card.entries.forEach { YumixDeckPrefs.setOn(ctx, it, true) }
        if ("deck" in YumixLayout.hidden.value) YumixLayout.toggle(ctx, "deck")
        NavPrefs.setTab(ctx, Screen.Videos.route, true)
    }

    private fun settle(ms: Long = 4_000) {
        val end = android.os.SystemClock.uptimeMillis() + ms
        while (android.os.SystemClock.uptimeMillis() < end) { runCatching { rule.waitForIdle() }; Thread.sleep(300) }
    }

    /** Waits up to [ms] for the hand to appear (it needs Discover / extension art first). */
    private fun deckShows(ms: Long): Boolean {
        val end = android.os.SystemClock.uptimeMillis() + ms
        while (android.os.SystemClock.uptimeMillis() < end) {
            runCatching { rule.waitForIdle() }
            if (has("yumix_deck")) return true
            Thread.sleep(500)
        }
        return false
    }

    @Test fun a_cardsSwitchedOffInSettingsAreGone() {
        val before = deckShows(25_000)
        log("R53_ITEM2_A before: deck=$before · ${FirstRun.onScreen(rule)}")
        FirstRun.shot("r53_item2_a_before")
        rule.runOnUiThread { YumixDeck.Card.entries.forEach { YumixDeckPrefs.setOn(ctx, it, false) } }
        settle()
        val after = has("yumix_deck")
        log("R53_ITEM2_A after: deck=$after")
        FirstRun.shot("r53_item2_a_after")
        assertTrue("every Yumix card switched off, the hand still shows", !after)
    }

    @Test fun b_cardsSectionSwitchedOffIsGone() {
        val before = deckShows(25_000)
        rule.runOnUiThread { if ("deck" !in YumixLayout.hidden.value) YumixLayout.toggle(ctx, "deck") }
        settle()
        val after = has("yumix_deck")
        log("R53_ITEM2_B before=$before after=$after")
        FirstRun.shot("r53_item2_b_after")
        assertTrue("Yumix cards section off, the hand still shows", !after)
    }

    @Test fun c_yumixTakenOffTheBarIsGone() {
        val tag = FirstRun.navTag(rule, "nav_tab_yumix")
        val before = has(tag)
        val ok = NavPrefs.setTab(ctx, Screen.Videos.route, false)
        settle()
        val after = has("nav_tab_yumix") || has("tv_nav_tab_yumix")
        log("R53_ITEM2_C setTab=$ok before=$before after=$after bar=${NavPrefs.config.value.routes} · ${FirstRun.onScreen(rule)}")
        FirstRun.shot("r53_item2_c_after")
        assertTrue("Yumix taken off the bar (accepted=$ok), its link still shows", !ok || !after)
    }
}
