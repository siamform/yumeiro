/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.OnlineSettings
import dev.asfakul.yumeiro.ui.navigation.TopNavPrefs
import dev.asfakul.yumeiro.ui.screens.online.YumixHeader
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * r50 items 21 / 24 / 32 / 44 (owner: "Show videos from" Classic and Modern not visible; missing on Yumix; gone after
 * the Yumeiro Stream extension) on the real app:
 *  - the button is on Yumix with the default top bar, whatever extensions are on (the built-in Yumeiro one counts);
 *  - its sheet has a Classic / Modern switch, and the two layouts differ even with one provider: Classic shows the
 *    provider chips, Modern a heading per provider.
 * Log tag YuR50Show; R50SHOW_RESULT PASS.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50ShowVideosDeviceTest {
    @get:Rule(order = 0) val hang = HangDumpRule()
    @get:Rule(order = 1) val perms = StartupPermissionsRule()
    @get:Rule(order = 2) val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun log(s: String) = Log.i("YuR50Show", s)
    private fun count(tag: String) = runCatching { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().size }.getOrDefault(0)
    private fun has(tag: String) = count(tag) > 0
    private fun tagsWith(prefix: String): List<String> = runCatching {
        rule.onAllNodesWithTag(prefix, true).fetchSemanticsNodes().size // keeps the tree fresh
        // The sheet is its own window: walk every root (onRoot() throws when there are two).
        val roots = rule.onAllNodes(androidx.compose.ui.test.isRoot(), true).fetchSemanticsNodes()
        val out = ArrayList<String>()
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.TestTag)?.let { if (it.startsWith(prefix)) out += it }
            n.children.forEach(::walk)
        }
        roots.forEach(::walk); out
    }.getOrDefault(emptyList())
    private fun settle(ms: Long = 900) { rule.waitForIdle(); SystemClock.sleep(ms); rule.waitForIdle() }
    private fun wait(what: String, ms: Long = 20_000, ok: () -> Boolean) {
        val done = runCatching { rule.waitUntil(ms) { runCatching(ok).getOrDefault(false) }; true }.getOrDefault(false)
        if (!done) FirstRun.shot("r50_show_fail_" + what.filter { it.isLetterOrDigit() }.take(30))
        assertTrue("$what (after ${ms}ms) · ${FirstRun.onScreen(rule)}", done)
    }
    private val yumixTab get() = if (Edition.isTv) "tv_nav_tab_yumix" else "nav_tab_yumix"
    private var classicWas = false

    @Before fun setUp() { TopNavPrefs.reset(ctx); classicWas = OnlineSettings.showVideosClassic.value; OnlineSettings.setShowVideosClassic(ctx, false) }
    @After fun tearDown() { OnlineSettings.setShowVideosClassic(ctx, classicWas) }

    @Test fun showVideosFromIsThereAndSwitchesLayout() {
        // The rule itself: only the built-in Yumeiro extension on still offers the button.
        assertEquals(1, YumixHeader.pickableCount(listOf(dev.asfakul.yumeiro.sources.hub.YumeiroHub.NAME)))
        assertTrue(YumixHeader.showExtensions(true, YumixHeader.pickableCount(listOf(dev.asfakul.yumeiro.sources.hub.YumeiroHub.NAME)), false))
        FirstRun.toTabs(rule); settle()
        FirstRun.clickTag(rule, yumixTab); settle()
        wait("Yumix", 60_000) { has("online_home") }
        log("providers=${dev.asfakul.yumeiro.online.ExtensionManager.providers().map { it.name }}")
        wait("Show videos from button", 120_000) { has("online_filter") }
        FirstRun.tapVisible(rule, "online_filter")
        wait("sheet") { has("online_filter_sheet") }
        // Modern: a heading per provider, no chips.
        wait("Modern: provider headings · ${tagsWith("online_filter")}", 30_000) { tagsWith("online_filter_provider_").isNotEmpty() }
        assertTrue("Modern has no chips", !has("online_filter-sources"))
        FirstRun.shot("r50_show_modern")
        wait("layout switch in the sheet") { has("online_filter-layout") }
        rule.onAllNodesWithTag("online_filter-layout", true)[0].performClick(); settle()
        assertTrue("switched to Classic", OnlineSettings.showVideosClassic.value)
        wait("Classic: provider chips · ${tagsWith("online_filter")}") { has("online_filter-sources") }
        assertTrue("Classic has no headings", tagsWith("online_filter_provider_").isEmpty())
        FirstRun.shot("r50_show_classic")
        rule.onAllNodesWithTag("online_filter-layout", true)[0].performClick(); settle()
        assertTrue("back to Modern", !OnlineSettings.showVideosClassic.value)
        wait("Modern again") { tagsWith("online_filter_provider_").isNotEmpty() }
        log("R50SHOW_RESULT PASS")
    }
}
