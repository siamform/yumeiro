/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.content.Context
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.ExtensionManager
import dev.asfakul.yumeiro.online.OnboardingGate
import dev.asfakul.yumeiro.online.OnlineDetail
import dev.asfakul.yumeiro.online.OnlineHistory
import dev.asfakul.yumeiro.online.OnlineRepository
import dev.asfakul.yumeiro.online.OnlineSession
import dev.asfakul.yumeiro.sources.drama.YumeiroDrama
import dev.asfakul.yumeiro.ui.screens.online.OnlineDetailScreen
import dev.asfakul.yumeiro.ui.theme.MTPlayerTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * r48 items 38 and 40 on a real series of the built-in drama source (live network):
 * a) Continue watching starts the player at the saved episode, without the title page;
 * b) the title page shows the last activity from another source and "Resume E2 here" plays that episode here.
 */
@RunWith(AndroidJUnit4::class)
class GroupR48ResumeDeviceTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun log(s: String) = Log.i("MTDeviceTest", s)

    private fun siteUp(): Boolean = runCatching {
        okhttp3.OkHttpClient.Builder().callTimeout(java.time.Duration.ofSeconds(20)).build()
            .newCall(okhttp3.Request.Builder().url("https://onshort.net/").header("User-Agent", com.lagradost.cloudstream3.USER_AGENT).build())
            .execute().use { it.code < 500 }
    }.getOrDefault(false)

    private fun series(): OnlineDetail {
        assumeTrue("onshort.net is unreachable from this machine", siteUp())
        assumeTrue("incognito on", !dev.asfakul.yumeiro.security.Privacy.incognito.value)
        OnboardingGate.release()
        ExtensionManager.start(ctx)
        val deadline = System.currentTimeMillis() + 60_000
        var api: com.lagradost.cloudstream3.MainAPI? = null
        while (api == null && System.currentTimeMillis() < deadline) { api = ExtensionManager.provider(YumeiroDrama.NAME); if (api == null) Thread.sleep(200) }
        assertTrue("built-in drama source not published", api != null)
        val catalog = "${dev.asfakul.yumeiro.sources.hub.YumeiroCatalog.PART}:"
        val urls = LinkedHashMap<String, String>()
        for (mp in api!!.mainPage) {
            if (urls.size >= 8) break
            val res = runCatching { runBlocking { api.getMainPage(1, com.lagradost.cloudstream3.MainPageRequest(mp.name, mp.data, false)) } }.getOrNull()
            res?.items?.flatMap { it.list }?.filterNot { catalog in it.url }?.forEach { if (urls.size < 8) urls.putIfAbsent(it.url, it.name) }
        }
        for ((url, _) in urls) {
            val d = runCatching { runBlocking { OnlineRepository.load(api, url) } }.getOrNull() ?: continue
            if (OnlineSession.episodesOf(d, OnlineSession.defaultVersion(d.versions)).count { it.episode != null } >= 3) return d
        }
        throw AssertionError("no series with 3 numbered episodes in ${urls.values}")
    }

    @After fun tearDown() { OnlineSession.end(); OnlineSession.cancelOpening() }

    @Test fun a_continuePlaysTheSavedEpisodeDirectly() {
        val d = series()
        val version = OnlineSession.defaultVersion(d.versions)
        val eps = OnlineSession.episodesOf(d, version)
        val e2 = eps.first { it.episode != null && eps.indexOf(it) >= 1 }
        OnlineHistory.ensureLoaded(ctx)
        OnlineHistory.record(ctx, d, version, e2, 300_000L, 1_200_000L)
        val entry = OnlineHistory.entry(d.api, d.url)!!
        var titlePage = false
        rule.runOnIdle { OnlineSession.resume(ctx, entry) { titlePage = true } }
        rule.waitUntil(60_000) { titlePage || OnlineSession.state.value != null }
        val s = OnlineSession.state.value
        log("R48_38 titlePage=$titlePage state=${s?.detail?.name} v=${s?.version} index=${s?.index} want=${eps.indexOf(e2)}")
        assertTrue("Continue opened the title page instead of the player", !titlePage)
        assertEquals("the saved episode plays", e2.data, s!!.episodes.getOrNull(s.index)?.data)
        log("R48_38_RESULT PASS")
    }

    @Test fun b_lastActivityFromAnotherSourceResumesHere() {
        val d = series()
        val version = OnlineSession.defaultVersion(d.versions)
        val eps = OnlineSession.episodesOf(d, version)
        val e2 = eps.filter { it.episode != null }[1]
        OnlineHistory.ensureLoaded(ctx)
        // The same title watched on another extension (other name and address), episode 2 at 5 of 20 min.
        OnlineHistory.remove(ctx, d.api, d.url)
        val other = d.copy(api = "R48 Other Source", url = d.url + "#r48-other")
        OnlineHistory.record(ctx, other, version, e2, 300_000L, 1_200_000L)
        rule.setContent { MTPlayerTheme { OnlineDetailScreen(d.api, d.url, onBack = {}, onOpenTitle = {}, onOpenExtensions = {}) } }
        rule.waitUntil(60_000) { rule.onAllNodesWithTag("online_detail_list", true).fetchSemanticsNodes().isNotEmpty() }
        val list = rule.onAllNodesWithTag("online_detail_list", true)[0]
        rule.waitUntil(30_000) { runCatching { list.performScrollToNode(hasTestTag("online_detail_last_activity")) }.isSuccess }
        val text = rule.onAllNodesWithTag("online_detail_last_activity_text", true).fetchSemanticsNodes().first()
            .config[SemanticsProperties.Text].joinToString { it.text }
        dev.asfakul.yumeiro.FirstRun.shot("r48_40_last_activity")
        log("R48_40 text='$text'")
        assertTrue("the other source is named: $text", text.contains("R48 Other Source"))
        assertTrue("the spot is shown: $text", text.contains("5:00"))
        rule.onAllNodesWithTag("online_detail_resume_here", true)[0].performClick()
        rule.waitUntil(30_000) { OnlineSession.state.value != null }
        val s = OnlineSession.state.value!!
        log("R48_40 playing api=${s.api} index=${s.index}")
        assertEquals("plays on this page's source", d.api, s.api)
        assertEquals("the same episode", e2.data, s.episodes.getOrNull(s.index)?.data)
        log("R48_40_RESULT PASS")
    }
}
