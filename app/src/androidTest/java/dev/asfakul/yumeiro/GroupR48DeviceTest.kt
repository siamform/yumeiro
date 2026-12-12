/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import dev.asfakul.yumeiro.ui.components.tabSwipe
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import dev.asfakul.yumeiro.ui.screens.online.QuickSkip
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.text.Cue
import androidx.media3.ui.PlayerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.asfakul.yumeiro.player.SubtitleStyle
import dev.asfakul.yumeiro.player.SubtitleStyleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** r48 device checks on a real emulator view tree. */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
@RunWith(AndroidJUnit4::class)
class GroupR48DeviceTest {
    @get:Rule val rule = createComposeRule()

    /**
     * Issue #94 "The position of subtitle isn't work": a cue with its own line position (what most stream WebVTT
     * carries) must move when the user raises "Height from bottom".
     */
    @Test fun subtitleHeightMovesPositionedCues() {
        var view: PlayerView? = null
        rule.setContent { AndroidView(factory = { c -> PlayerView(c).also { view = it } }, modifier = Modifier.fillMaxSize()) }
        rule.waitForIdle()
        val pv = view!!
        val sv = pv.subtitleView!!
        rule.runOnIdle {
            // line 0.85 of the picture, the way a WebVTT `line:85%` cue arrives from the parser.
            sv.setCues(listOf(Cue.Builder().setText("Positioned cue").setLine(0.85f, Cue.LINE_TYPE_FRACTION).setLineAnchor(Cue.ANCHOR_TYPE_END).build()))
        }
        val lifted = SubtitleStyle(followSystem = false, lift = 0.2f)
        rule.runOnIdle { SubtitleStyleSettings.applyTo(pv, lifted, null) }
        Thread.sleep(600); rule.waitForIdle()
        val h = sv.height
        val ty = rule.runOnIdle { sv.translationY }
        Log.i("MTDeviceTest", "R48_94 subtitle height=$h translationY=$ty")
        assertTrue("subtitle view laid out", h > 0)
        assertEquals("the caption layer is raised by the user's height", -(h * 0.2f), ty, 3f)

        rule.runOnIdle { SubtitleStyleSettings.applyTo(pv, lifted.copy(lift = 0f), null) }
        Thread.sleep(600); rule.waitForIdle()
        assertEquals("back down at 0", 0f, rule.runOnIdle { sv.translationY }, 3f)
        Log.i("MTDeviceTest", "R48_94_RESULT PASS")
    }

    /**
     * Item 12: with no intro times known, the visible controls offer the user's quick skip; tapping it seeks ahead by
     * exactly that length, and "Off" removes it.
     */
    @Test fun quickSkipSeeksByTheChosenLength() {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        dev.asfakul.yumeiro.online.OnlineSettings.init(ctx)
        val before = dev.asfakul.yumeiro.online.OnlineSettings.quickSkipSec.value
        try {
            dev.asfakul.yumeiro.online.OnlineSettings.setQuickSkip(ctx, 90)
            var pos = 10_000L
            val handle = dev.asfakul.yumeiro.ui.screens.video.PlayerHandle({ pos }, { 1_400_000L }, { pos = it })
            rule.setContent { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) { QuickSkip(handle, visible = true) } }
            rule.onNode(androidx.compose.ui.test.hasTestTag("online_quick_skip")).assertExists().performClick()
            rule.waitForIdle()
            assertEquals(100_000L, pos)
            Log.i("GroupR48", "quickSkip 90s: 10000 -> $pos")
            rule.runOnIdle { dev.asfakul.yumeiro.online.OnlineSettings.setQuickSkip(ctx, 0) }
            rule.waitForIdle()
            rule.onNode(androidx.compose.ui.test.hasTestTag("online_quick_skip")).assertDoesNotExist()
        } finally { dev.asfakul.yumeiro.online.OnlineSettings.setQuickSkip(ctx, before) }
    }

    /** Item 9: the Up next card shows the next episode's artwork when it has one, and the plain countdown when not. */
    @Test fun upNextCardShowsArtwork() {
        var item by androidx.compose.runtime.mutableStateOf(dev.asfakul.yumeiro.data.model.VideoItem(id = "n", title = "Episode 2", durationMs = 0, uri = "", thumbnailUri = "https://example.invalid/e2.jpg"))
        rule.setContent { dev.asfakul.yumeiro.ui.screens.video.UpNextCard(item, 3, {}, {}) }
        rule.onNode(androidx.compose.ui.test.hasTestTag("video_up_next_art")).assertExists()
        rule.onNode(androidx.compose.ui.test.hasTestTag("video_up_next_countdown")).assertExists()
        rule.runOnIdle { item = item.copy(thumbnailUri = null, uri = "https://example.invalid/x.m3u8") }
        rule.waitForIdle()
        rule.onNode(androidx.compose.ui.test.hasTestTag("video_up_next_art")).assertDoesNotExist()
        Log.i("MTDeviceTest", "R48_9_RESULT PASS")
    }

    /**
     * Item 15: a streamed YouTube Music song is written to the song cache as it plays; once it was read to the end it
     * counts as cached (offline-playable) and Clear cache empties it. Real SimpleCache on the device's cache folder.
     */
    @androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
    @Test fun streamedSongIsCachedForOffline() {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val id = "r48CacheTst"
        val body = ByteArray(300_000) { (it % 251).toByte() }
        val upstream = androidx.media3.datasource.ByteArrayDataSource(body)
        val src = dev.asfakul.yumeiro.youtube.music.SongCache.dataSource(ctx, upstream)
        val spec = androidx.media3.datasource.DataSpec(android.net.Uri.parse(dev.asfakul.yumeiro.youtube.YouTubeAudioDataSource.uriFor(id)))
        src.open(spec); val buf = ByteArray(16_384); var total = 0
        while (true) { val n = src.read(buf, 0, buf.size); if (n == androidx.media3.common.C.RESULT_END_OF_INPUT) break; total += n }
        src.close()
        assertEquals(body.size, total)
        assertTrue("whole song cached", dev.asfakul.yumeiro.youtube.music.SongCache.isComplete(ctx, id))
        assertTrue(id in dev.asfakul.yumeiro.youtube.music.SongCache.cachedIds(ctx))
        // Offline: a second play reads only the cache (the upstream would fail now).
        val offline = dev.asfakul.yumeiro.youtube.music.SongCache.dataSource(ctx, object : androidx.media3.datasource.BaseDataSource(true) {
            override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long = throw java.io.IOException("offline")
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = throw java.io.IOException("offline")
            override fun getUri(): android.net.Uri? = null
            override fun close() {}
        })
        offline.open(spec); var again = 0
        while (true) { val n = offline.read(buf, 0, buf.size); if (n == androidx.media3.common.C.RESULT_END_OF_INPUT) break; again += n }
        offline.close()
        assertEquals(body.size, again)
        kotlinx.coroutines.runBlocking { dev.asfakul.yumeiro.backup.ResetCenter.clearCache(ctx) }
        assertTrue("cleared", id !in dev.asfakul.yumeiro.youtube.music.SongCache.cachedIds(ctx))
        Log.i("MTDeviceTest", "R48_15_RESULT PASS bytes=$total")
    }

    /** Item 24: Classic (provider chips over one list) and Modern (provider headings) "Show videos from". */
    @Test fun showVideosFromClassicAndModern() {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val names = listOf("Alpha", "Bravo", "Charlie", "Delta")
        val prov = mapOf("Alpha" to "CloudStream", "Bravo" to "CloudStream", "Charlie" to "SkyStream", "Delta" to "SkyStream")
        dev.asfakul.yumeiro.online.OnlineSettings.setShowVideosClassic(ctx, true)
        try {
            rule.setContent {
                dev.asfakul.yumeiro.ui.screens.online.SourceFilterSheet(
                    names = names, selected = null, status = { dev.asfakul.yumeiro.ui.screens.online.SourceStatus.Idle },
                    onPick = {}, onDismiss = {}, group = { prov[it] },
                )
            }
            rule.waitUntil(10_000) { rule.onAllNodesWithTag("online_filter-sources", true).fetchSemanticsNodes().isNotEmpty() }
            assertTrue("classic: every row in one list", names.all { rule.onAllNodesWithTag("online_filter_$it", true).fetchSemanticsNodes().isNotEmpty() })
            rule.onNodeWithTag("online_filter-source-SkyStream", true).performClick(); rule.waitForIdle()
            assertTrue("chip narrows to SkyStream", rule.onAllNodesWithTag("online_filter_Alpha", true).fetchSemanticsNodes().isEmpty() &&
                rule.onAllNodesWithTag("online_filter_Charlie", true).fetchSemanticsNodes().isNotEmpty())
            dev.asfakul.yumeiro.online.OnlineSettings.setShowVideosClassic(ctx, false); rule.waitForIdle()
            rule.waitUntil(10_000) { rule.onAllNodesWithTag("online_filter_provider_CloudStream", true).fetchSemanticsNodes().isNotEmpty() }
            assertTrue("modern: no chips", rule.onAllNodesWithTag("online_filter-sources", true).fetchSemanticsNodes().isEmpty())
            assertTrue("modern: provider headings", rule.onAllNodesWithTag("online_filter_provider_SkyStream", true).fetchSemanticsNodes().isNotEmpty())
            Log.i("MTDeviceTest", "R48_24_RESULT PASS")
        } finally { dev.asfakul.yumeiro.online.OnlineSettings.setShowVideosClassic(ctx, false) }
    }

    /** Item 31: a sideways swipe with real drift over a vertical list switches tabs; one over a sideways row doesn't. */
    @Test fun tabSwipeWorksOverVerticalListsAndSparesRows() {
        var tab by androidx.compose.runtime.mutableIntStateOf(0)
        rule.setContent {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxSize().testTag("r48_list").tabSwipe(tab, 3, { tab = it; Log.i("MTDeviceTest", "R48_31 tab=$it") }),
            ) {
                item {
                    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().height(120.dp).testTag("r48_row")) {
                        items(30) { androidx.compose.foundation.layout.Box(Modifier.size(100.dp, 120.dp)) { androidx.compose.material3.Text("r$it") } }
                    }
                }
                items(80) { androidx.compose.material3.Text("line $it", Modifier.fillMaxWidth().height(56.dp)) }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("r48_list").performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(width * 0.85f, height * 0.6f), androidx.compose.ui.geometry.Offset(width * 0.2f, height * 0.6f + 60f), 220)
        }
        rule.waitForIdle()
        assertEquals("swipe with 60 px drift over the list moves to the next tab", 1, tab)
        rule.onNodeWithTag("r48_row").performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(width * 0.85f, height * 0.5f), androidx.compose.ui.geometry.Offset(width * 0.15f, height * 0.5f + 10f), 220)
        }
        rule.waitForIdle()
        assertEquals("a swipe on a sideways row scrolls the row, the tab stays", 1, tab)
        Log.i("MTDeviceTest", "R48_31_RESULT PASS")
    }


    /**
     * r48 item 28: the bell on an Upcoming row keeps a reminder, "Your reminders" shows it with a countdown, and at
     * its air time one run of the reminder worker posts exactly one notice (a second run sends none).
     */
    @Test fun upcomingReminderBellShelfAndOneNotice() {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val day = java.time.LocalDate.now().plusDays(1)
        val e = dev.asfakul.yumeiro.online.upcoming.Upcoming.Entry("YuR48 Remind Show", day, 1, null, 1, 4, 4, 987654L, time = java.time.LocalTime.of(20, 0))
        java.io.File(ctx.cacheDir, "upcoming_${dev.asfakul.yumeiro.online.upcoming.Upcoming.Kind.SERIES.file}.json")
            .writeText(dev.asfakul.yumeiro.online.upcoming.Upcoming.encodeCache(listOf(e)))
        dev.asfakul.yumeiro.ui.screens.online.UpcomingPrefs.setKind(ctx, dev.asfakul.yumeiro.online.upcoming.Upcoming.Kind.SERIES)
        val rr = dev.asfakul.yumeiro.online.upcoming.ReleaseReminders
        rr.load(ctx)
        val key = rr.keyOf(e, dev.asfakul.yumeiro.online.upcoming.Upcoming.Kind.SERIES)
        if (rr.isOn(key)) rr.remove(ctx, key)
        dev.asfakul.yumeiro.notify.Inbox.ensureLoaded(ctx)
        dev.asfakul.yumeiro.notify.Inbox.items.value.filter { it.id.startsWith("rel-$key|") }.forEach { dev.asfakul.yumeiro.notify.Inbox.remove(ctx, it.id) }
        rule.setContent { dev.asfakul.yumeiro.ui.theme.MTPlayerTheme { dev.asfakul.yumeiro.ui.screens.online.UpcomingScreen(onBack = {}, onSearch = {}) } }
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("upcoming_remind", true).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithTag("upcoming_remind", true)[0].performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("upcoming_reminder_$key", true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(rule.onAllNodesWithTag("upcoming_remind_on", true).fetchSemanticsNodes().isNotEmpty())
        val cd = rule.onAllNodesWithTag("upcoming_reminder_countdown", true).fetchSemanticsNodes()
            .joinToString { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.joinToString { it.text } }
        Log.i("MTDeviceTest", "R48_28 countdown=$cd")
        assertTrue(cd, cd.contains("S1 E4") && cd.contains("in "))
        // The worker run at 20:05 on the day: one notice, then none.
        val zone = java.time.ZoneId.systemDefault()
        dev.asfakul.yumeiro.notify.NotifySettings.set(ctx, dev.asfakul.yumeiro.notify.NotifySettings.Key.EPISODES, true)
        val at = day.atTime(20, 5).atZone(zone).toInstant()
        val sent1 = kotlinx.coroutines.runBlocking { rr.run(ctx, at, zone) }
        val sent2 = kotlinx.coroutines.runBlocking { rr.run(ctx, at.plusSeconds(600), zone) }
        dev.asfakul.yumeiro.notify.Inbox.ensureLoaded(ctx)
        val inbox = dev.asfakul.yumeiro.notify.Inbox.items.value.count { it.id.startsWith("rel-$key|") }
        Log.i("MTDeviceTest", "R48_28 sent1=$sent1 sent2=$sent2 inbox=$inbox")
        assertEquals(1, sent1); assertEquals(0, sent2); assertEquals(1, inbox)
        assertTrue("series reminder stays for the next episode", rr.isOn(key))
        rr.remove(ctx, key)
        Log.i("MTDeviceTest", "R48_28_RESULT PASS")
    }
}
