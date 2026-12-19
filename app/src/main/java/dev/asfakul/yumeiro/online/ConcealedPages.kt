/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import java.util.Collections
import java.util.WeakHashMap

/**
 * r61 (crash log `native crash-1797657737584`, 2.7.1 on a Galaxy A35): the app closed during a video at PSS 1012 MB,
 * with the main thread waiting inside WebView's frame callback. A promotional window an extension opens is concealed in
 * place (window alpha 0, [ExtensionWindowWatch]) and stays attached for as long as the extension keeps it, often the
 * whole session. An alpha-0 window is still drawn every frame, and a web page inside it (an ad banner, a video) kept
 * running and drawing unseen next to the player, growing memory until Android closed the app.
 *
 * [quiet] stops that: the window's content is made invisible (the decor view itself stays visible, so the extension's
 * `Dialog.isShowing()` is still true and its own dismiss() still works) and every web page in it is paused.
 * [wake] puts the content and pages back exactly as they were when the user asks to see the window. Main thread only.
 */
internal object ConcealedPages {
    private const val TAG = "ExtensionWindows"

    private class Quieted(val visibility: Map<View, Int>, val pages: List<WebView>)

    private val quieted: MutableMap<View, Quieted> = Collections.synchronizedMap(WeakHashMap())

    fun isQuiet(root: View): Boolean = root in quieted

    /** Hides [root]'s content and pauses its web pages. */
    fun quiet(root: View) {
        if (root in quieted) return
        val group = root as? ViewGroup ?: return
        val visibility = LinkedHashMap<View, Int>()
        for (i in 0 until group.childCount) group.getChildAt(i).let { c -> visibility[c] = c.visibility; c.visibility = View.INVISIBLE }
        val pages = ArrayList<WebView>().also { collect(root, it, 0) }
        pages.forEach { w -> runCatching { w.onPause() } }
        quieted[root] = Quieted(visibility, pages)
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) { quieted.remove(v) }
        })
        Log.i(TAG, "concealed window: content hidden, ${pages.size} web page(s) paused")
    }

    /** Puts [root]'s content and pages back as they were before [quiet]. */
    fun wake(root: View) {
        val q = quieted.remove(root) ?: return
        q.visibility.forEach { (v, vis) -> v.visibility = vis }
        q.pages.forEach { w -> runCatching { w.onResume() } }
    }

    private fun collect(v: View, out: MutableList<WebView>, depth: Int) {
        if (depth > MAX_DEPTH || out.size >= MAX_PAGES) return
        if (v is WebView) { out += v; return }
        if (v is ViewGroup) for (i in 0 until v.childCount) collect(v.getChildAt(i), out, depth + 1)
    }

    private const val MAX_DEPTH = 24
    private const val MAX_PAGES = 8
}
