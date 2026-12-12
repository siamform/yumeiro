/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lagradost.cloudstream3.MainPageRequest
import dev.asfakul.yumeiro.sources.ecosystem.EcosystemRegistry
import dev.asfakul.yumeiro.sources.ecosystem.SkyStreamAdapter
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * r48 item 18 ("SkyStream sources are detected, then fail at runtime"): real public SkyStream
 * repositories, added and installed through the app's own path (addRepo → available → install →
 * publish) and every plugin's home page run on the real QuickJS. A site that is down, blocks the
 * emulator's network or answers with a captcha is the site's problem and only logged; what must
 * not happen is a plugin refused by Yumeiro (publish problem) or a failure that comes from the
 * runtime itself (a missing SkyStream global, a helper with the wrong shape, a syntax the engine
 * can't read). Needs network; nothing is bundled from those repositories.
 */
@RunWith(AndroidJUnit4::class)
class SkyStreamRealPluginsDeviceTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun log(s: String) = Log.i("MTDeviceTest", s)

    private val repos = listOf(
        "https://raw.githubusercontent.com/akashdh11/skystream-plugins/main/repo.json",
        "https://raw.githubusercontent.com/arranoust/MiraiExt-SkyStream/main/repo.json",
        "https://raw.githubusercontent.com/Gowaru/kaisen_repo/main/repo.json",
        "https://raw.githubusercontent.com/Niloy-Sarker/skystream-bdix-plugins/main/repo.json",
    )

    /** Text that can only come from Yumeiro's side of the bridge, not from a site. */
    private val runtimeMarks = listOf(
        "is not defined", "is not a function", "SyntaxError", "not supported yet", "ReferenceError",
        "is not defined by this plugin", "InternalError", "out of memory", "stack overflow",
    )

    @Test fun realSkyStreamPluginsInstallPublishAndRun(): Unit = runBlocking {
        val added = repos.map { url -> url to EcosystemRegistry.addRepo(ctx, url) }
        added.forEach { (u, r) -> log("R48_18 repo $u -> ${r.exceptionOrNull()?.message ?: "ok"}") }
        val offered = EcosystemRegistry.available(ctx).filter { (repo, _) -> repo.url in repos }
        log("R48_18 offered ${offered.size}: ${offered.map { it.second.id }}")
        assertTrue("the repositories list plugins", offered.size >= 8)

        val installed = offered.mapNotNull { (repo, e) ->
            EcosystemRegistry.install(ctx, repo, e).onFailure { log("R48_18 install ${e.id} FAILED ${it.message}") }.getOrNull()
        }
        log("R48_18 installed ${installed.size}/${offered.size}")
        EcosystemRegistry.publish(ctx)
        val refused = EcosystemRegistry.problems.value.filterKeys { k -> installed.any { it.key == k } }
        log("R48_18 publish problems $refused")

        val runtimeFailures = ArrayList<String>()
        var sources = 0
        var withRows = 0
        for (p in installed) {
            val apis = runCatching { SkyStreamAdapter.buildAll(ctx, p, EcosystemRegistry.dirOf(ctx, p)) { it } }
                .onFailure { runtimeFailures += "${p.id}: build ${it.message}" }.getOrDefault(emptyList())
            for (api in apis) {
                sources++
                val t0 = System.currentTimeMillis()
                val r = withTimeoutOrNull(60_000) { runCatching { api.getMainPage(1, MainPageRequest("Home", "", false)) } }
                val ms = System.currentTimeMillis() - t0
                val err = when { r == null -> "timeout"; else -> r.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName } }
                val rows = r?.getOrNull()?.items.orEmpty()
                if (rows.any { it.list.isNotEmpty() }) withRows++
                log("R48_18 home ${api.name} (${api.mainUrl}) ${ms}ms rows=${rows.map { it.name + ":" + it.list.size }} err=$err")
                if (err != null && runtimeMarks.any { err.contains(it, true) }) runtimeFailures += "${api.name}: $err"
            }
        }
        log("R48_18 summary sources=$sources withRows=$withRows refused=${refused.size} runtime=${runtimeFailures}")
        installed.forEach { EcosystemRegistry.uninstall(ctx, it.key) }
        repos.forEach { EcosystemRegistry.removeRepo(ctx, it) }
        assertTrue("Yumeiro refused plugins: $refused", refused.isEmpty())
        assertTrue("runtime failures: $runtimeFailures", runtimeFailures.isEmpty())
        assertTrue("at least one real plugin shows a home page ($withRows of $sources)", withRows >= 1)
        log("R48_18_RESULT PASS sources=$sources withRows=$withRows")
    }
}
