/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * r62 (HANDOVER P2-9 clean-up: it had no test): which window is the activity's, which window is concealed, and which
 * WebViews a window holds. WebViewQuiet hides exactly these while the player covers the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WindowRootsTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun root(type: Int? = null, alpha: Float? = null) = FrameLayout(ctx).apply {
        if (type != null || alpha != null) {
            layoutParams = WindowManager.LayoutParams(type ?: WindowManager.LayoutParams.TYPE_APPLICATION).also { p ->
                if (alpha != null) p.alpha = alpha
            }
        }
    }

    @Test fun theActivityRootIsTheBaseApplicationWindowWhereverItIs() {
        val dialog = root(WindowManager.LayoutParams.TYPE_APPLICATION)
        val activity = root(WindowManager.LayoutParams.TYPE_BASE_APPLICATION)
        val popup = root(WindowManager.LayoutParams.TYPE_APPLICATION_PANEL)
        assertSame(activity, WindowRoots.activityRoot(listOf(dialog, activity, popup)))
    }

    @Test fun withoutABaseApplicationWindowTheFirstRootIsTakenAndNoRootsGiveNull() {
        val a = root(WindowManager.LayoutParams.TYPE_APPLICATION)
        val b = root() // no window layout params at all
        assertSame(a, WindowRoots.activityRoot(listOf(a, b)))
        assertSame(b, WindowRoots.activityRoot(listOf(b, a)))
        assertNull(WindowRoots.activityRoot(emptyList()))
    }

    @Test fun onlyANearlyTransparentWindowIsConcealed() {
        assertTrue(WindowRoots.concealed(root(alpha = 0f)))
        assertTrue(WindowRoots.concealed(root(alpha = 0.01f)))
        assertFalse(WindowRoots.concealed(root(alpha = 0.02f)))
        assertFalse(WindowRoots.concealed(root(alpha = 1f)))
        assertFalse("no window params: a normal view", WindowRoots.concealed(root()))
        val plain = FrameLayout(ctx).apply { layoutParams = ViewGroup.LayoutParams(1, 1) }
        assertFalse("not window params", WindowRoots.concealed(plain))
    }

    @Test fun everyWebViewInTheTreeIsFoundOnceAndTheWalkStopsAtAWebView() {
        val top = WebView(ctx)
        val inner = WebView(ctx)
        val nestedInWebView = WebView(ctx)
        top.addView(nestedInWebView) // a WebView is a ViewGroup; what it holds is its own business
        val tree = FrameLayout(ctx).apply {
            addView(View(ctx))
            addView(top)
            addView(LinearLayout(ctx).apply { addView(FrameLayout(ctx).apply { addView(inner) }) })
        }
        val seen = ArrayList<WebView>()
        WindowRoots.forEachWebView(tree) { seen += it }
        assertEquals(listOf(top, inner), seen)
        val alone = ArrayList<WebView>()
        WindowRoots.forEachWebView(inner) { alone += it }
        assertEquals("a root that is itself a WebView", listOf(inner), alone)
        val none = ArrayList<WebView>()
        WindowRoots.forEachWebView(View(ctx)) { none += it }
        assertTrue(none.isEmpty())
    }

    @Test fun listingTheRootsNeverThrows() {
        // Robolectric has no real window manager; whatever it reports, the call returns a list (never throws).
        WindowRoots.all()
    }
}
