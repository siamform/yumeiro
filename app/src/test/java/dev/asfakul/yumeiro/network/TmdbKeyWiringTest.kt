/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * r75: where the person's own TMDB key is used. The key rules and the interceptor are in `:core-network` since
 * restructure P2-9d-2b (`TmdbKeyTest` there); this test keeps the app's side.
 */
class TmdbKeyWiringTest {
    private val src = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private fun read(p: String) = File(src, p).readText()

    /** P2-9d-2c: the shared client is in `:core-android-network`. */
    private val networkSrc = listOf(File("../core-android-network/src/main/kotlin"), File("core-android-network/src/main/kotlin")).first { it.isDirectory }

    /** The shared client adds it, Nuvio scrapers get it, it is sealed and goes into the locked backup. */
    @Test fun theKeyIsWiredWhereItIsUsed() {
        assertTrue(File(networkSrc, "dev/asfakul/yumeiro/network/NetworkClient.kt").readText().contains(".addInterceptor(TmdbKey)"))
        assertTrue(read("dev/asfakul/yumeiro/sources/ecosystem/NuvioAdapter.kt").contains("TmdbKey.forScrapers()?.let { put(\"TMDB_API_KEY\", it) }"))
        assertTrue(read("dev/asfakul/yumeiro/online/OnlineSettings.kt").contains("writeSecret(\"tmdb_key\""))
        assertTrue(dev.asfakul.yumeiro.backup.SecretsBackup.nameOk("tmdb_key"))
        assertEquals("X-Tmdb-Key", TmdbKey.HEADER)
    }

    /** P2-9d-2b: the app gives the module the saved key (read on every call) and both Cloud hosts, before the network settings attach. */
    @Test fun theAppSetsTheHooksBeforeTheNetworkStarts() {
        val app = read("dev/asfakul/yumeiro/MTApplication.kt")
        val key = app.indexOf("TmdbKey.savedKey = { dev.asfakul.yumeiro.online.OnlineSettings.tmdbKey.value }")
        val hosts = app.indexOf("TmdbKey.cloudHosts = setOf(dev.asfakul.yumeiro.BuildConfig.CLOUD_HOST, dev.asfakul.yumeiro.BuildConfig.CLOUD_HUB_FALLBACK)")
        val attach = app.indexOf("NetworkSettings.attach(this)")
        assertTrue("the key hook is set", key > 0)
        assertTrue("the hosts are set", hosts > 0)
        assertTrue("both before the network settings attach", attach > key && attach > hosts)
    }

    /** P2-9d-2c: the proxy's two kill switches and its error words come from the app, before the proxy attaches. */
    @Test fun theAppSetsTheProxyHooksBeforeTheProxyAttaches() {
        val app = read("dev/asfakul/yumeiro/MTApplication.kt")
        val hooks = listOf(
            "AppProxy.proxyFlag = { FeatureFlags.on(it, FeatureFlags.Flag.APP_PROXY) }",
            "AppProxy.reachFirstFlag = { FeatureFlags.isOn(FeatureFlags.Flag.PROXY_REACH_FIRST) }",
            "AppProxy.friendlyError = { e, fallback -> dev.asfakul.yumeiro.online.OnlineErrors.friendly(e, fallback) }",
        ).map { app.indexOf(it) }
        val attach = app.indexOf("AppProxy.attach(this)")
        assertTrue("all three hooks are set: $hooks", hooks.all { it > 0 })
        assertTrue("all before the proxy attaches", hooks.all { it < attach })
        assertTrue("and before the network settings attach", hooks.all { it < app.indexOf("NetworkSettings.attach(this)") })
    }
}
