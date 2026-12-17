/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.app.AlertDialog
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.ExtensionPopups
import dev.asfakul.yumeiro.online.ExtensionWindowWatch
import dev.asfakul.yumeiro.online.web.VerificationCenter
import dev.asfakul.yumeiro.ui.components.AppMessages
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.yumeirotest.fakeext.FakeExtension

/**
 * r55 item 29 (XD Movies), on a device. Sweep 50045626235: Yumeiro's own silent check of huh.xdmovies.wtf failed
 * (FAILED hold), then XD Movies opened its own "Quick security check" window and Yumeiro closed it at once as if
 * the user had closed it, so every XD Movies title failed to open. Here the same order is played with the test
 * extension: the extension's check window must stay open (hidden) behind one Verify card, and Verify shows it.
 */
@RunWith(AndroidJUnit4::class)
class R55Item29DeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun log(s: String) = Log.i("YuR55Item29", s)
    private fun <T> ui(block: () -> T): T { var r: Result<T>? = null; inst.runOnMainSync { r = runCatching(block) }; inst.waitForIdleSync(); return r!!.getOrThrow() }
    private var dialog: AlertDialog? = null

    @Before fun setUp() {
        FirstRun.toTabs(rule)
        ExtensionPopups.testExtensionPrefix = "org.yumeirotest."
        ExtensionPopups.setMode(ctx, ExtensionPopups.Mode.QUIET)
        AppMessages.current.value?.let { AppMessages.dismiss(it.id) }
    }

    @After fun tearDown() {
        runCatching { ui { dialog?.dismiss() } }
        ExtensionPopups.testExtensionPrefix = null
    }

    @Test fun theExtensionsOwnCheckStaysOpenAfterYumeirosSilentCheckFailed() {
        val host = "check${System.currentTimeMillis() % 1_000_000}.xdmovies-test.org"
        VerificationCenter.report(host, VerificationCenter.Outcome.FAILED, "FakeExt")
        assertFalse("setup: the site is on its FAILED hold", VerificationCenter.mayAsk(host))
        val d = ui { FakeExtension.securityCheck(rule.activity, "https://$host/movies/title-1") }
        dialog = d
        val t0 = System.currentTimeMillis()
        var closedAfter = -1L
        while (System.currentTimeMillis() - t0 < 12_000) {
            if (!ui { d.isShowing }) { closedAfter = System.currentTimeMillis() - t0; break }
            Thread.sleep(250)
        }
        val root = d.window?.decorView
        log("after 12 s: showing=${ui { d.isShowing }} closedAfter=$closedAfter concealed=${root?.let { ExtensionWindowWatch.isConcealed(it) }} card=${AppMessages.current.value?.text}")
        FirstRun.shot("r55_item29_check_kept")
        assertTrue("the extension's own check window was closed after $closedAfter ms", closedAfter < 0 && ui { d.isShowing })
        assertTrue("it is not put over the screen by itself", root != null && ExtensionWindowWatch.isConcealed(root))
        runCatching { rule.waitUntil(8_000) { AppMessages.current.value?.text?.contains(host) == true } }
        assertTrue("no Verify card for $host: ${AppMessages.current.value?.text}", AppMessages.current.value?.text?.contains(host) == true)
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasTestTag("app_message_action"), true).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(androidx.compose.ui.test.hasTestTag("app_message_action"), true)[0].performClick()
        inst.waitForIdleSync(); Thread.sleep(800); inst.waitForIdleSync()
        log("after Verify: showing=${ui { d.isShowing }} concealed=${ExtensionWindowWatch.isConcealed(root!!)}")
        FirstRun.shot("r55_item29_check_shown")
        assertTrue("Verify did not show the extension's check", ui { d.isShowing } && !ExtensionWindowWatch.isConcealed(root))
    }
}
