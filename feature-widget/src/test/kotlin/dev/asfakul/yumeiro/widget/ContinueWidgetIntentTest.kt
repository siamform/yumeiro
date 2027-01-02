/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import coil.imageLoader
import coil.size.Size
import dev.asfakul.yumeiro.continuewatching.ContinueEntry
import dev.asfakul.yumeiro.continuewatching.OpenTitle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Restructure P2-11c-3: the widget's intent and poster checks, moved from the app's ContinueWidgetUpdatesTest with the
 * widget's code (they use its internals). The shell's side (the main screen, the online item) stays in the app's test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContinueWidgetIntentTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val host = WidgetHost { Intent(it, Activity::class.java) }
    private val entry = ContinueEntry("Demo", "https://x/Frieren", "Frieren", "https://img/p.jpg", emptyMap(), "TvSeries", "E1", 300_000, 1_200_000)

    /** The intent a tap sends reads back as the same title; the action and extra names are a stable contract. */
    @Test fun theOpenIntentReadsBackAsTheSameTitle() {
        val intent = ContinueWidget.openIntent(ctx, host, entry)
        assertEquals("dev.asfakul.yumeiro.OPEN_TITLE", intent.action)
        assertEquals("the host's screen", Activity::class.java.name, intent.component?.className)
        assertTrue("a new task, one copy", intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0 && intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertEquals(listOf("api", "url", "name", "poster", "type"), listOf(ContinueWidget.EXTRA_API, ContinueWidget.EXTRA_URL,
            ContinueWidget.EXTRA_NAME, ContinueWidget.EXTRA_POSTER, ContinueWidget.EXTRA_TYPE))
        assertEquals(OpenTitle("Frieren", "https://x/Frieren", "Demo", "https://img/p.jpg", "TvSeries"), ContinueWidget.itemFrom(intent))
        assertNull("another action is not a title", ContinueWidget.itemFrom(Intent("x")))
        assertNull("no url is not a title", ContinueWidget.itemFrom(Intent(ContinueWidget.ACTION_OPEN_TITLE).putExtra("api", "Demo")))
        assertNull("no api is not a title", ContinueWidget.itemFrom(Intent(ContinueWidget.ACTION_OPEN_TITLE).putExtra("url", "https://x/")))
        assertNull(ContinueWidget.itemFrom(null))
        assertEquals("a missing name reads as empty", OpenTitle("", "https://x/", "Demo", null, null),
            ContinueWidget.itemFrom(Intent(ContinueWidget.ACTION_OPEN_TITLE).putExtra("api", "Demo").putExtra("url", "https://x/")))
    }

    /** BUG-004: posters load through the app's one image loader, with the widget's size, a software bitmap and the headers. */
    @Test fun postersUseTheAppsImageLoader() {
        assertSame(ctx.imageLoader, WidgetPoster.loader(ctx))
        assertSame("no new loader per render", WidgetPoster.loader(ctx), WidgetPoster.loader(ctx))
        val req = WidgetPoster.request(ctx, "https://img/p.jpg", mapOf("Referer" to "https://r/"))
        assertEquals(Size(192, 288), runBlocking { req.sizeResolver.size() })
        assertFalse("RemoteViews need a software bitmap", req.allowHardware)
        assertEquals("https://r/", req.headers["Referer"])
        // Gradle runs a module's tests from the module's folder.
        val files = File("src/main/kotlin/dev/asfakul/yumeiro/widget").listFiles()!!.filter { it.extension == "kt" }
        assertTrue("the widget's sources are read", files.size >= 4)
        for (f in files) assertFalse("${f.name} builds its own ImageLoader again", f.readText().contains("ImageLoader.Builder("))
    }
}
