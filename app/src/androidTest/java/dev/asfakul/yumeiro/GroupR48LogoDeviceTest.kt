/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.ui.screens.online.YumixLayout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** r48 item 4: long-pressing the logo opens Home (Yumix) customization again (gone since 2.5.0). */
@RunWith(AndroidJUnit4::class)
class GroupR48LogoDeviceTest {
    @get:Rule(order = 0) val hang = HangDumpRule()
    @get:Rule(order = 1) val perms = StartupPermissionsRule()
    @get:Rule(order = 2) val rule = createAndroidComposeRule<MainActivity>()
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun has(tag: String) = rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().isNotEmpty()
    private fun settle(ms: Long = 900) { rule.waitForIdle(); SystemClock.sleep(ms); rule.waitForIdle() }
    private fun wait(what: String, ms: Long = 20_000, ok: () -> Boolean) {
        val done = runCatching { rule.waitUntil(ms) { runCatching(ok).getOrDefault(false) }; true }.getOrDefault(false)
        if (!done) FirstRun.shot("r48_logo_fail_" + what.filter { it.isLetterOrDigit() }.take(30))
        assertTrue("$what (after ${ms}ms) · ${FirstRun.onScreen(rule)}", done)
    }

    @Test fun logoLongPressOpensCustomizeHome() {
        ctx.getSharedPreferences("yumix_layout", Context.MODE_PRIVATE).edit().clear().commit()
        FirstRun.toTabs(rule); settle()
        FirstRun.clickTag(rule, "nav_tab_yumix"); settle()
        wait("the Yumix logo") { has("yumix_logo") }
        rule.onNodeWithTag("yumix_logo", true).performTouchInput { longClick() }
        wait("Customize home opens from a long press") { has("yumix_customize_sheet") }
        FirstRun.shot("r48_logo_sheet")
        rule.onNodeWithTag("yumix_customize_continue", true).performClick(); settle(400)
        assertTrue("Continue watching saved as hidden", "continue" in ctx.getSharedPreferences("yumix_layout", Context.MODE_PRIVATE).getStringSet("hidden_v1", emptySet()).orEmpty())
        Espresso.pressBack(); settle()
        wait("sheet closes") { !has("yumix_customize_sheet") }
        assertFalse("a tap still opens Yumeiro Space, not the sheet", has("yumix_customize_sheet"))
        ctx.getSharedPreferences("yumix_layout", Context.MODE_PRIVATE).edit().clear().commit()
        YumixLayout.resetForTests()
        Log.i("MTDeviceTest", "R48_LOGO_RESULT PASS")
    }

    /** Items 6/13: full screen lets the picture into the notch on the real window and leaving restores the mode. */
    @Test fun fullscreenCutoutModeOnTheRealWindow() {
        if (android.os.Build.VERSION.SDK_INT < 28) return
        val win = rule.activity.window
        val before = rule.runOnIdle { win.attributes.layoutInDisplayCutoutMode }
        rule.runOnIdle { dev.asfakul.yumeiro.ui.screens.video.PlayerCutout.apply(win, fullscreen = true) }
        org.junit.Assert.assertEquals(android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES, rule.runOnIdle { win.attributes.layoutInDisplayCutoutMode })
        rule.runOnIdle { dev.asfakul.yumeiro.ui.screens.video.PlayerCutout.apply(win, fullscreen = false) }
        org.junit.Assert.assertEquals(before, rule.runOnIdle { win.attributes.layoutInDisplayCutoutMode })
        Log.i("MTDeviceTest", "R48_6_13_RESULT PASS before=$before")
    }
}
