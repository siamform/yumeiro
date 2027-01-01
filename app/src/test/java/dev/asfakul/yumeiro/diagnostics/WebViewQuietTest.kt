/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import android.app.Dialog
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * r62 (HANDOVER P2-9 clean-up: it had no test): while the player covers the app, the WebViews behind it stop drawing
 * and get their own visibility back afterwards. A dialog shown above the player is the user's and stays; a concealed
 * one is quieted too. An attached WebView whose client can't survive a renderer crash gets the guard.
 * Robolectric gives real window roots here (the activity's window and each dialog's).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebViewQuietTest {
    private var covered = false
    private val activity by lazy { Robolectric.buildActivity(ComponentActivity::class.java).setup().get() }
    private val dialogs = ArrayList<Dialog>()

    @Before fun hook() {
        WebViewQuiet.coveredNow = { covered }
    }

    @After fun clear() {
        covered = false
        WebViewQuiet.step() // restores anything still quieted, so the object's state never leaks into another test
        dialogs.forEach { it.dismiss() }
        WebViewQuiet.coveredNow = { dev.asfakul.yumeiro.online.PlayingNow.covered }
    }

    private fun webViewInActivity(): WebView {
        val w = WebView(activity)
        activity.setContentView(FrameLayout(activity).apply { addView(w) })
        ShadowLooper.idleMainLooper()
        return w
    }

    private fun webViewInDialog(alpha: Float = 1f): WebView {
        val w = WebView(activity)
        val d = Dialog(activity)
        d.setContentView(w)
        d.window!!.attributes = d.window!!.attributes.also { it.alpha = alpha }
        d.show()
        dialogs += d
        ShadowLooper.idleMainLooper()
        return w
    }

    @Test fun theWebViewBehindThePlayerStopsDrawingAndComesBackAfter() {
        val w = webViewInActivity()
        assertEquals(View.VISIBLE, w.visibility)
        covered = true
        val during = WebViewQuiet.step()
        assertEquals(View.INVISIBLE, w.visibility)
        assertEquals(1, during.quieted)
        covered = false
        val after = WebViewQuiet.step()
        assertEquals(View.VISIBLE, w.visibility)
        assertEquals(0, after.quieted)
    }

    @Test fun aViewItsOwnerHidMeanwhileStaysHidden() {
        val w = webViewInActivity()
        covered = true
        WebViewQuiet.step()
        w.visibility = View.GONE // the owner's own change while the player was up
        covered = false
        WebViewQuiet.step()
        assertEquals(View.GONE, w.visibility)
    }

    @Test fun aShownDialogAboveThePlayerIsLeftAloneAndAConcealedOneIsQuieted() {
        val behind = webViewInActivity()
        val shown = webViewInDialog()
        val concealed = webViewInDialog(alpha = 0f)
        covered = true
        val s = WebViewQuiet.step()
        assertEquals(3, s.roots)
        assertEquals(View.INVISIBLE, behind.visibility)
        assertEquals("a dialog the user sees (a captcha)", View.VISIBLE, shown.visibility)
        assertEquals(View.INVISIBLE, concealed.visibility)
        covered = false
        WebViewQuiet.step()
        assertEquals(View.VISIBLE, behind.visibility)
        assertEquals(View.VISIBLE, concealed.visibility)
    }

    @Test fun aClientWithoutRendererGoneHandlingGetsTheGuardAndAHandlingOneDoesNot() {
        val plain = webViewInActivity()
        plain.webViewClient = WebViewClient()
        val own = object : WebViewClient() {
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail?) = true
        }
        val handled = webViewInDialog()
        handled.webViewClient = own
        covered = true // a walk runs whenever the player covers the app
        WebViewQuiet.step()
        assertTrue(plain.webViewClient is RenderGoneGuard)
        assertSame(own, handled.webViewClient)
    }
}
