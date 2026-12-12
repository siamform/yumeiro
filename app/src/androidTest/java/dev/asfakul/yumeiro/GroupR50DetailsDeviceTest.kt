/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lagradost.cloudstream3.DubStatus
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.addEpisodes
import com.lagradost.cloudstream3.newAnimeLoadResponse
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.utils.ExtractorLink
import dev.asfakul.yumeiro.online.OnlineHistory
import dev.asfakul.yumeiro.online.OnlineRepository
import dev.asfakul.yumeiro.online.OnlineSession
import dev.asfakul.yumeiro.sources.SourceHub
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * r50 items 46 / 47 on a real emulator (owner: "stream details don't show correctly for the selected Sub / Dub and
 * season"; "watch progress is not correct against the user's watch history; Yumeiro supports all extensions at once").
 * The user watched S2E3 (Sub) halfway on extension B. The same show's page on extension A must open on Season 2, offer
 * "Continue S2E3", mark S2E1 and S2E2 watched, and keep all that after switching to Dub; picking Season 1 plays S1E1.
 * Log tag YuR50Details; R50_DETAILS_RESULT PASS is the evidence.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50DetailsDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @get:Rule val hang = HangDumpRule()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val tag = System.nanoTime().toString().takeLast(6)
    private val show = "Yu Cross Show $tag"
    private val apiA = "YuR50 A $tag"
    private val apiB = "YuR50 B $tag"
    private fun log(s: String) = Log.i("YuR50Details", s)

    class Show(override var name: String, override var mainUrl: String, private val show: String, private val dub: Boolean) : MainAPI() {
        override val supportedTypes = setOf(TvType.Anime)
        override suspend fun load(url: String): LoadResponse = newAnimeLoadResponse(show, url, TvType.Anime) {
            fun eps(v: String) = (1..2).flatMap { s -> (1..4).map { e -> newEpisode("$mainUrl/$v/s${s}e$e", { episode = e; season = s; name = "Ep $e" }, false) } }
            addEpisodes(DubStatus.Subbed, eps("sub"))
            if (dub) addEpisodes(DubStatus.Dubbed, eps("dub"))
        }
        override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) = false
    }

    @After fun tearDown() {
        SourceHub.remove(BRIDGE)
        runCatching { OnlineHistory.removeWhere(ctx) { it.api == apiA || it.api == apiB } }
    }

    private fun has(t: String) = rule.onAllNodesWithTag(t, true).fetchSemanticsNodes().isNotEmpty()
    private fun sem(t: String) = runCatching { rule.onAllNodesWithTag(t, false).fetchSemanticsNodes().first().config.toString() }.getOrDefault("")
    private fun scrollTo(t: String) = runCatching { rule.onNodeWithTag("online_detail_list").performScrollToNode(hasTestTag(t)); rule.waitForIdle(); true }.getOrDefault(false)
    private val watchedTile = hasTestTag("online_episode") and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Watched")
    private fun watchedCount(): Int { scrollTo("online_episode"); return rule.onAllNodes(watchedTile, true).fetchSemanticsNodes().size }
    private fun playText(): String { scrollTo("online_detail_play"); return sem("online_detail_play") }
    private fun waitFor(what: String, ms: Long = 15_000, cond: () -> Boolean) {
        val ok = runCatching { rule.waitUntil(ms) { runCatching(cond).getOrDefault(false) }; true }.getOrDefault(false)
        if (!ok) FirstRun.shot("r50_details_${what.replace(' ', '_')}")
        assertTrue("$what · play=${sem("online_detail_play")} seasons=${sem("online_seasons")} audio=${sem("online_audio")} watched=${runCatching { watchedCount() }.getOrNull()} · ${FirstRun.onScreen(rule)}", ok)
    }

    @Test fun pageFollowsTheWholeWatchHistory() {
        FirstRun.toTabs(rule)
        FirstRun.dismissPrompts(rule)
        val a = Show(apiA, "https://a$tag.invalid", show, dub = true)
        val b = Show(apiB, "https://b$tag.invalid", show, dub = false)
        SourceHub.publishVideo(BRIDGE, SourceHub.Ecosystem.CLOUDSTREAM, listOf(a, b))
        OnlineRepository.clearCaches()
        // Watched on extension B: S2E3 in Sub, 5 of 23 minutes.
        val detailB = runBlocking { OnlineRepository.map(b, b.load("${b.mainUrl}/title/1")) }
        val vB = detailB.versions.first()
        val epB = OnlineSession.episodesOf(detailB, vB).first { it.season == 2 && it.episode == 3 }
        OnlineHistory.record(ctx, detailB, vB, epB, 300_000L, 1_400_000L)
        log("seeded ${detailB.api} $vB ${epB.data}")

        val urlA = "${a.mainUrl}/title/1"
        rule.runOnUiThread { com.lagradost.cloudstream3.utils.AppContextUtils.loadResult(urlA, apiA, show) }
        waitFor("page ready", 60_000) { has("online_detail_list") && has("online_detail_play") }
        FirstRun.shot("r50_details_open")
        waitFor("opens on Season 2 (history's season)") { "Season 2" in sem("online_seasons") }
        waitFor("Continue S2E3 from the other extension") { playText().let { "S2E3" in it && "Continue" in it } }
        waitFor("S2E1 and S2E2 marked watched") { watchedCount() == 2 }

        // Switch Sub ↔ Dub: still the same episode and marks.
        scrollTo("online_audio")
        val before = sem("online_audio")
        rule.onAllNodesWithTag("online_audio", true)[0].performClick(); rule.waitForIdle()
        val other = rule.onAllNodes(SemanticsMatcher("an unselected version") { n ->
            n.config.getOrElseNullable(SemanticsProperties.TestTag) { null }?.startsWith("online_version_") == true &&
                n.config.getOrElseNullable(SemanticsProperties.Selected) { null } != true
        }, true)
        other[0].performClick(); rule.waitForIdle()
        FirstRun.shot("r50_details_other_version")
        waitFor("switched version") { sem("online_audio") != before }
        waitFor("Continue S2E3 in the other version") { playText().let { "S2E3" in it && "Continue" in it } }
        waitFor("marks kept in the other version") { watchedCount() == 2 }

        // Pick Season 1: Play plays its first episode.
        scrollTo("online_seasons")
        rule.onAllNodesWithTag("online_seasons", true)[0].performClick(); rule.waitForIdle()
        rule.onAllNodesWithTag("online_seasons_option", true)[0].performClick(); rule.waitForIdle()
        FirstRun.shot("r50_details_season1")
        waitFor("Season 1 picked") { "Season 1" in sem("online_seasons") }
        waitFor("Play S1E1 for the picked season") { playText().let { "S1E1" in it && "Continue" !in it } }
        log("R50_DETAILS_RESULT PASS")
    }

    private companion object { const val BRIDGE = "yu-r50-details" }
}
