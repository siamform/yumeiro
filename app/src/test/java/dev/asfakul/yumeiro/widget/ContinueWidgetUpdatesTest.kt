/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import coil.imageLoader
import coil.size.Size
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.continuewatching.ContinueEntry
import dev.asfakul.yumeiro.continuewatching.ContinueSource
import dev.asfakul.yumeiro.continuewatching.OpenTitle
import dev.asfakul.yumeiro.di.AppGraph
import dev.asfakul.yumeiro.di.ShellWidgetHost
import dev.asfakul.yumeiro.event.EventBus
import dev.asfakul.yumeiro.online.OnlineContinueSource
import dev.asfakul.yumeiro.online.OnlineDetail
import dev.asfakul.yumeiro.online.OnlineEpisode
import dev.asfakul.yumeiro.online.OnlineHistory
import dev.asfakul.yumeiro.online.OnlineItem
import dev.asfakul.yumeiro.online.OnlineKind
import dev.asfakul.yumeiro.online.OnlineSettings
import dev.asfakul.yumeiro.profiles.Profiles
import dev.asfakul.yumeiro.profiles.ProfilesLockState
import dev.asfakul.yumeiro.security.Privacy
import dev.asfakul.yumeiro.security.core.PrivacyState
import dev.asfakul.yumeiro.security.core.ProfileLockState
import dev.asfakul.yumeiro.ui.navigation.toOnlineItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import java.net.Socket

/**
 * G12 "widget data updates" (deferred from OMT-8): the placed widget follows the watch history.
 * The widget is hosted by Robolectric's AppWidgetManager; every update the app sends is applied to
 * the hosted view, which is what a launcher shows.
 *
 * r51 (P0 flake): Robolectric applies an update on the thread that sends it, here the widget's IO render
 * thread, one view at a time, while the test reads the views on the main thread. A read could see the new
 * title next to the old subtitle (CI 48948066107: empty title, subtitle still "E1 · Demo"). A launcher
 * applies an update in one go on its own thread, so the app never shows that mix. Every check now waits
 * for the title and the subtitle together ([awaitShown]); the expected states are as strict as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContinueWidgetUpdatesTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private var id = 0

    @Before fun place() {
        OnlineHistory.clear(ctx)
        Privacy.setIncognito(ctx, false)
        id = shadowOf(AppWidgetManager.getInstance(ctx)).createWidget(ContinueWidget::class.java, R.layout.widget_continue)
        ContinueWidget.refresh(ctx)
        awaitTitle(ctx.getString(R.string.widget_empty_title))
    }

    @After fun tidy() {
        Privacy.setIncognito(ctx, false)
        val me = Profiles.currentId(ctx)
        Profiles.setPin(ctx, me, null)
        Profiles.setBiometric(ctx, me, false)
        OnlineHistory.clear(ctx)
    }

    private fun view(): View = shadowOf(AppWidgetManager.getInstance(ctx)).getViewFor(id)
    private fun title() = view().findViewById<TextView>(R.id.widget_title).text.toString()
    private fun subtitle() = view().findViewById<TextView>(R.id.widget_subtitle).text.toString()

    /** What the widget shows, title and subtitle read together. */
    private data class Shown(val title: String, val subtitle: String)
    private fun shown() = Shown(title(), subtitle())

    /**
     * Waits until the widget shows [want] as its title and a subtitle that passes [subtitleOk], both in the
     * same read, so a half-applied update (new title, old subtitle) is never taken as the final state.
     */
    private fun awaitShown(want: String, why: String = "any", ms: Long = 5_000, subtitleOk: (String) -> Boolean = { true }): Shown {
        val end = System.currentTimeMillis() + ms
        var last = shown()
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            last = shown()
            if (last.title == want && subtitleOk(last.subtitle)) return last
            Thread.sleep(25)
        }
        throw AssertionError("widget never showed title \"$want\" with subtitle $why; last shown: $last")
    }
    private fun awaitTitle(want: String, ms: Long = 5_000) { awaitShown(want, ms = ms) }
    private fun awaitHidden() = awaitShown(ctx.getString(R.string.widget_empty_title), "containing \"Hidden\"") { it.contains("Hidden") }

    private fun detail(name: String, poster: String? = null, type: String = "TvSeries", headers: Map<String, String> = emptyMap()) = OnlineDetail(
        "Demo", "https://x/$name", name, OnlineKind.SERIES, type, poster, null, headers, null, 2020,
        emptyList(), null, null, null, null, emptyMap(), emptyMap(), emptyList(),
    )
    private fun ep(n: Int) = OnlineEpisode("ep-$n", null, 1, n, null, null, 24)

    @Test fun showsTheLastWatchedTitleAndItsProgress() {
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(1), 300_000, 1_200_000)
        awaitShown("Frieren", "starting with \"E1\"") { it.startsWith("E1") }
        assertEquals(View.VISIBLE, view().findViewById<View>(R.id.widget_progress).visibility)
    }

    @Test fun aTitlePlayedAgainAfterRemovalComesBack() {
        // remove() refreshed the widget to empty; the next save of the same title was throttled for
        // 2 minutes (same key), so the widget stayed empty while the title was playing.
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(1), 300_000, 1_200_000)
        awaitTitle("Frieren")
        OnlineHistory.remove(ctx, "Demo", "https://x/Frieren")
        awaitTitle(ctx.getString(R.string.widget_empty_title))
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(1), 310_000, 1_200_000)
        awaitTitle("Frieren")
    }

    @Test fun theNextEpisodeShowsAtOnce() {
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(1), 1_150_000, 1_200_000)
        awaitTitle("Frieren")
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(2), 5_000, 1_200_000)
        awaitShown("Frieren", "starting with \"E2\" (still shows the old episode?)") { it.startsWith("E2") }
    }

    @Test fun incognitoHidesAndRestores() {
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(1), 300_000, 1_200_000)
        awaitTitle("Frieren")
        Privacy.setIncognito(ctx, true)
        awaitHidden()
        // Once hidden it stays hidden: no older render may repaint the title over it.
        val until = System.currentTimeMillis() + 500
        while (System.currentTimeMillis() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("incognito widget repainted", ctx.getString(R.string.widget_empty_title), title())
            Thread.sleep(25)
        }
        assertTrue(subtitle(), subtitle().contains("Hidden"))
        Privacy.setIncognito(ctx, false)
        awaitShown("Frieren", "starting with \"E1\"") { it.startsWith("E1") }
    }

    /**
     * r51: the flake above, repeated. 200 incognito on/off cycles; every cycle must reach the complete hidden
     * state and then the complete title state again. With the old read (title first, subtitle on its own) this
     * found the half-applied update; see the class note.
     */
    @Test fun incognitoOnOffManyTimesAlwaysShowsACompleteState() {
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(1), 300_000, 1_200_000)
        awaitShown("Frieren", "starting with \"E1\"") { it.startsWith("E1") }
        repeat(200) { cycle ->
            Privacy.setIncognito(ctx, true)
            val hidden = awaitHidden()
            assertTrue("cycle $cycle: $hidden", hidden.subtitle.contains("Hidden"))
            Privacy.setIncognito(ctx, false)
            val back = awaitShown("Frieren", "starting with \"E1\"") { it.startsWith("E1") }
            assertTrue("cycle $cycle: $back", back.subtitle.startsWith("E1"))
        }
    }

    @Test fun aSlowPosterNeverPaintsAnOlderStateOverANewerOne() {
        // A server that accepts and never answers: the poster load waits for its 8 s timeout.
        ServerSocket(0).use { server ->
            val held = mutableListOf<Socket>()
            val acceptor = Thread { runCatching { while (true) held += server.accept() } }.apply { isDaemon = true; start() }
            OnlineHistory.record(ctx, detail("Frieren", "http://127.0.0.1:${server.localPort}/p.jpg"), "", ep(1), 300_000, 1_200_000)
            Thread.sleep(500) // the render for Frieren is now waiting on the poster
            OnlineHistory.remove(ctx, "Demo", "https://x/Frieren")
            awaitTitle(ctx.getString(R.string.widget_empty_title))
            // Let the old render's poster time out; it must not bring the removed title back.
            val end = System.currentTimeMillis() + 10_000
            while (System.currentTimeMillis() < end) {
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals("a stale render repainted a removed title", ctx.getString(R.string.widget_empty_title), title())
                Thread.sleep(100)
            }
            acceptor.interrupt(); held.forEach { runCatching { it.close() } }
        }
    }

    // Restructure P2-11a: the audit gaps (audits/widget.md §15) and the BUG-002, BUG-004 and BUG-005 regressions.

    /** BUG-005: a PIN on the open profile hides the widget at once (it waited for the next progress save). */
    @Test fun aPinOnTheOpenProfileHidesAndRestores() {
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(1), 300_000, 1_200_000)
        awaitTitle("Frieren")
        assertTrue(Profiles.setPin(ctx, Profiles.currentId(ctx), "1234"))
        awaitHidden()
        assertTrue(Profiles.setPin(ctx, Profiles.currentId(ctx), null))
        awaitShown("Frieren", "starting with \"E1\"") { it.startsWith("E1") }
    }

    /** BUG-005: the biometric lock on the open profile hides the widget at once. */
    @Test fun aBiometricLockOnTheOpenProfileHidesAndRestores() {
        OnlineHistory.record(ctx, detail("Frieren"), "", ep(1), 300_000, 1_200_000)
        awaitTitle("Frieren")
        assertTrue(Profiles.setBiometric(ctx, Profiles.currentId(ctx), true))
        awaitHidden()
        assertTrue(Profiles.setBiometric(ctx, Profiles.currentId(ctx), false))
        awaitTitle("Frieren")
    }

    /** BUG-005: an 18+ title leaves the widget when 18+ content is turned off or kept private, and comes back. */
    @Test fun the18PlusSettingsReRenderTheWidget() {
        val adultWas = OnlineSettings.adult.value
        val privateWas = OnlineSettings.adultPrivate.value
        try {
            OnlineSettings.setAdult(ctx, true)
            OnlineSettings.setAdultPrivate(ctx, false)
            OnlineHistory.record(ctx, detail("Night", type = "NSFW"), "", ep(1), 300_000, 1_200_000)
            awaitTitle("Night")
            OnlineSettings.setAdult(ctx, false)
            awaitShown(ctx.getString(R.string.widget_empty_title), "the empty note") { it == ctx.getString(R.string.widget_empty_body) }
            OnlineSettings.setAdult(ctx, true)
            awaitTitle("Night")
            OnlineSettings.setAdultPrivate(ctx, true)
            awaitShown(ctx.getString(R.string.widget_empty_title), "the empty note") { it == ctx.getString(R.string.widget_empty_body) }
        } finally {
            OnlineSettings.setAdult(ctx, adultWas)
            OnlineSettings.setAdultPrivate(ctx, privateWas)
        }
    }

    /** The intent a tap sends reads back as the same title; the action and extra names are a stable contract. */
    @Test fun theOpenIntentReadsBackAsTheSameTitle() {
        OnlineHistory.record(ctx, detail("Frieren", "https://img/p.jpg"), "", ep(1), 300_000, 1_200_000)
        // P2-11b: the widget's entry comes from the ContinueSource contract, the tap opens the shell's main screen.
        val e = OnlineContinueSource(ctx).latest()!!
        val intent = ContinueWidget.openIntent(ctx, ShellWidgetHost, e)
        assertEquals("dev.asfakul.yumeiro.OPEN_TITLE", intent.action)
        assertEquals(dev.asfakul.yumeiro.MainActivity::class.java.name, intent.component?.className)
        assertEquals(listOf("api", "url", "name", "poster", "type"), listOf(ContinueWidget.EXTRA_API, ContinueWidget.EXTRA_URL,
            ContinueWidget.EXTRA_NAME, ContinueWidget.EXTRA_POSTER, ContinueWidget.EXTRA_TYPE))
        assertEquals(OpenTitle(e.name, e.url, e.api, e.posterUrl, e.type), ContinueWidget.itemFrom(intent))
        assertEquals(OpenTitle("Frieren", "https://x/Frieren", "Demo", "https://img/p.jpg", "TvSeries"), ContinueWidget.itemFrom(intent))
        // The shell still opens the same online item as before the move.
        assertEquals(OnlineItem("Frieren", "https://x/Frieren", "Demo", "https://img/p.jpg", emptyMap(), "TvSeries"), ContinueWidget.itemFrom(intent)!!.toOnlineItem())
        assertEquals("another action is not a title", null, ContinueWidget.itemFrom(android.content.Intent("x")))
        assertEquals("no url is not a title", null, ContinueWidget.itemFrom(android.content.Intent(ContinueWidget.ACTION_OPEN_TITLE).putExtra("api", "Demo")))
    }

    /** P2-11b: the source maps the feed's first title field by field (the widget showed the same before). */
    @Test fun theSourceIsTheFeedsFirstTitle() {
        assertEquals(null, OnlineContinueSource(ctx).latest())
        OnlineHistory.record(ctx, detail("Frieren", "https://img/p.jpg"), "", ep(2), 300_000, 1_200_000)
        val h = OnlineHistory.forFeed(OnlineHistory.entries.value).first()
        assertEquals(
            ContinueEntry(h.api, h.url, h.name, h.posterUrl, h.posterHeaders, h.type, h.episodeLabel, h.positionMs, h.durationMs),
            OnlineContinueSource(ctx).latest(),
        )
    }

    /** P2-11b: the graph binds the widget's contracts to the app's objects, and restarts for a new Application. */
    @Test fun theGraphBindsTheWidgetsContracts() {
        val k = GlobalContext.get()
        assertSame("the graph was started for this test's Application", ctx, k.get<android.app.Application>())
        assertSame(AppGraph.events, k.get<EventBus>())
        assertSame(Privacy, k.get<PrivacyState>())
        assertSame(ShellWidgetHost, k.get<WidgetHost>())
        assertTrue(k.get<ContinueSource>() is OnlineContinueSource)
        assertTrue(k.get<ProfileLockState>() is ProfilesLockState)
        val before = k
        AppGraph.start(ctx as android.app.Application)
        assertSame("a second start for the same Application does nothing", before, GlobalContext.get())
    }

    /** P2-11b: one subscription per process, however often attach runs (Robolectric runs onCreate per test). */
    @Test fun attachSubscribesOnce() {
        val n = AppGraph.events.subscriberCount
        assertEquals("onCreate attached the widget", 1, n)
        ContinueWidget.attach(ctx, AppGraph.events)
        ContinueWidget.attach(ctx, AppGraph.events)
        assertEquals(1, AppGraph.events.subscriberCount)
    }

    /** P2-11b: a change published right after attach returns is not lost (the subscription is in place by then). */
    @Test fun anEventRightAfterAttachIsHandled() {
        OnlineHistory.record(ctx, detail("Dandadan", null), "", ep(1), 300_000, 1_200_000)
        awaitTitle("Dandadan")
        ContinueWidget.attach(ctx, AppGraph.events)
        Privacy.setIncognito(ctx, true)
        try {
            awaitShown(ctx.getString(R.string.widget_empty_title), "the hidden note") { it == ctx.getString(R.string.widget_hidden) }
        } finally {
            Privacy.setIncognito(ctx, false)
        }
        awaitTitle("Dandadan")
    }

    /** P2-11b: no code outside the widget calls it; the shell only attaches it and reads its open intent. */
    @Test fun nothingCallsTheWidgetDirectly() {
        val root = File("src/main/java/dev/asfakul/yumeiro")
        val allowed = mapOf(
            "MTApplication.kt" to listOf("widget.ContinueWidget.attach(this, dev.asfakul.yumeiro.di.AppGraph.events)"),
            "MainActivity.kt" to listOf("widget.ContinueWidget.itemFrom(intent)"),
        )
        for (f in root.walkTopDown().filter { it.extension == "kt" && it.parentFile.name != "widget" }) {
            var text = f.readText()
            allowed[f.name]?.forEach { text = text.replace(it, "") }
            assertFalse("${f.path} calls the widget", text.contains("ContinueWidget"))
        }
    }

    /** BUG-004: posters load through the app's one image loader, with the widget's size, a software bitmap and the headers. */
    @Test fun postersUseTheAppsImageLoader() {
        assertSame(ctx.imageLoader, WidgetPoster.loader(ctx))
        assertSame("no new loader per render", WidgetPoster.loader(ctx), WidgetPoster.loader(ctx))
        val req = WidgetPoster.request(ctx, "https://img/p.jpg", mapOf("Referer" to "https://r/"))
        assertEquals(Size(192, 288), runBlocking { req.sizeResolver.size() })
        assertFalse("RemoteViews need a software bitmap", req.allowHardware)
        assertEquals("https://r/", req.headers["Referer"])
        for (f in File("src/main/java/dev/asfakul/yumeiro/widget").listFiles()!!.filter { it.extension == "kt" }) {
            assertFalse("${f.name} builds its own ImageLoader again", f.readText().contains("ImageLoader.Builder("))
        }
    }

    /** BUG-005: the start refresh (P2-11b: attach) runs after Privacy.load (never from the warm-up thread, which may run before it). */
    @Test fun theStartRefreshComesAfterThePrivacyLoad() {
        val app = File("src/main/java/dev/asfakul/yumeiro/MTApplication.kt").readText()
        val load = app.indexOf("security.Privacy.load(this)")
        val start = app.indexOf("widget.ContinueWidget.attach(this, dev.asfakul.yumeiro.di.AppGraph.events)")
        assertTrue("both in onCreate: $load $start", load >= 0 && start >= 0)
        assertTrue("the widget's start refresh runs after Privacy.load", load < start)
        for (f in listOf("startup/PrefsWarmup.kt", "startup/AppStartup.kt")) {
            assertFalse("$f refreshes the widget", File("src/main/java/dev/asfakul/yumeiro/$f").readText().contains("ContinueWidget"))
        }
    }
}

/** BUG-002: the hidden note is translated (it was an English literal in every language). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "de")
class ContinueWidgetHiddenNoteTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @After fun tidy() { Privacy.setIncognito(ctx, false); OnlineHistory.clear(ctx) }

    @Test fun theHiddenNoteIsInTheAppsLanguage() {
        OnlineHistory.clear(ctx)
        val id = shadowOf(AppWidgetManager.getInstance(ctx)).createWidget(ContinueWidget::class.java, R.layout.widget_continue)
        Privacy.setIncognito(ctx, true)
        val want = "Ausgeblendet, solange der Inkognitomodus oder die App-Sperre aktiv ist"
        assertEquals(want, ctx.getString(R.string.widget_hidden))
        val end = System.currentTimeMillis() + 5_000
        var last = ""
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            last = shadowOf(AppWidgetManager.getInstance(ctx)).getViewFor(id).findViewById<TextView>(R.id.widget_subtitle).text.toString()
            if (last == want) break
            Thread.sleep(25)
        }
        assertEquals(want, last)
        assertNotEquals("Hidden while incognito or app lock is on", last)
    }
}
