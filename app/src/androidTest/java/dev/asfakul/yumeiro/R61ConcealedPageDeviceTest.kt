/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.app.AlertDialog
import android.util.Log
import android.webkit.WebView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.ExtensionPopups
import dev.asfakul.yumeiro.online.ExtensionWindowWatch
import dev.asfakul.yumeiro.ui.components.AppMessages
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.yumeirotest.fakeext.FakeExtension
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * r61 crash log `native crash-1797657737584` (2.7.1, Galaxy A35): the app closed during a video at PSS 1012 MB. The
 * main thread was waiting inside WebView's frame callback (ExternalBeginFrameSourceAndroid.doFrame), so a web page was
 * still drawing while the video played. Extension promotional windows are concealed in place (window alpha 0) and stay
 * attached as long as the extension keeps them; a web page inside kept running and drawing every frame, unseen, for
 * the whole session. Here an extension's animated ad window is concealed: its page must stop drawing and running, the
 * extension must still see its dialog as open, and Show must bring the page back running.
 */
@RunWith(AndroidJUnit4::class)
class R61ConcealedPageDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private fun log(s: String) = Log.i("YuR61Conceal", s)
    private fun <T> ui(block: () -> T): T { var r: Result<T>? = null; inst.runOnMainSync { r = runCatching(block) }; inst.waitForIdleSync(); return r!!.getOrThrow() }
    private var dialog: AlertDialog? = null

    @Before fun setUp() {
        FirstRun.toTabs(rule)
        ExtensionPopups.testExtensionPrefix = "org.yumeirotest."
        ExtensionPopups.testPlayerOnScreen = null
        ctx.getSharedPreferences("extension_popups", 0).edit().clear().commit()
        ExtensionPopups.setMode(ctx, ExtensionPopups.Mode.QUIET)
        ExtensionPopups.held.value.forEach { ExtensionPopups.discard(it.id) }
        AppMessages.current.value?.let { AppMessages.dismiss(it.id) }
    }

    @After fun tearDown() {
        runCatching { ui { dialog?.dismiss() } }
        ExtensionPopups.held.value.forEach { ExtensionPopups.discard(it.id) }
        ExtensionPopups.testExtensionPrefix = null
        ctx.getSharedPreferences("extension_popups", 0).edit().clear().commit()
    }

    private fun frames(web: WebView): Int {
        val out = LinkedBlockingQueue<String>()
        ui { web.evaluateJavascript("window.yuFrames|0") { out.put(it ?: "0") } }
        return out.poll(5, TimeUnit.SECONDS)?.trim('"')?.toIntOrNull() ?: -1
    }

    /** Animation frames the page drew in [ms]. */
    private fun drawnIn(web: WebView, ms: Long): Int { val a = frames(web); Thread.sleep(ms); return frames(web) - a }

    @Test fun aConcealedExtensionPageStopsDrawingAndShowBringsItBack() {
        val (d, web) = ui { FakeExtension.animatedAd(rule.activity) }
        dialog = d
        Thread.sleep(2_500)
        val root = d.window!!.decorView
        val concealed = ui { ExtensionWindowWatch.isConcealed(root) }
        val hidden = drawnIn(web, 3_000)
        val shown = ui { web.isShown }
        log("concealed=$concealed showing=${ui { d.isShowing }} webShown=$shown framesWhileConcealed=$hidden held=${ExtensionPopups.held.value.size}")
        assertTrue("setup: the promotional window is concealed", concealed)
        assertTrue("the extension must still see its dialog as open", ui { d.isShowing })
        assertFalse("the concealed page is still on screen for WebView", shown)
        assertTrue("the concealed page drew $hidden animation frames in 3 s", hidden <= 3)

        val held = ExtensionPopups.held.value.single { it.view === root }
        ui { ExtensionPopups.reveal(held.id) }
        Thread.sleep(1_000)
        val after = drawnIn(web, 3_000)
        log("after Show: concealed=${ui { ExtensionWindowWatch.isConcealed(root) }} webShown=${ui { web.isShown }} frames=$after")
        FirstRun.shot("r61_concealed_page_shown")
        assertTrue("Show did not bring the page back", ui { web.isShown } && !ui { ExtensionWindowWatch.isConcealed(root) })
        assertTrue("the shown page is not running again ($after frames in 3 s)", after >= 20)
    }
}
