/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.URLClassLoader
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Restructure P2-9b: [SmartDns] and [AutoBypassInterceptor] read the app's settings, kill switch, connection signal
 * and log through [DnsEnvironment]. These pin that each hook is asked where the app object was asked before, in the
 * same order, and that the defaults are what the app objects gave before they were set up.
 */
class DnsEnvironmentTest {
    private val events = CopyOnWriteArrayList<String>()
    private val saved = CopyOnWriteArrayList<Set<String>>()
    private val logs = CopyOnWriteArrayList<Pair<String, String>>()
    private val public = InetAddress.getByAddress("site.example", byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
    private val alt = InetAddress.getByAddress("site.example", byteArrayOf(104, 16, 0, 1))

    @Before fun setUp() = reset()
    @After fun tearDown() = reset()

    private fun reset() {
        DnsEnvironment.ensureLoaded = {}
        DnsEnvironment.settings = { DnsConfig() }
        DnsEnvironment.fallbackAllowed = { true }
        DnsEnvironment.saveBypass = {}
        DnsEnvironment.online = { true }
        DnsEnvironment.log = { _, _ -> }
        SmartDns.system = Dns.SYSTEM
        SmartDns.alternativeOverride = null
        SmartDns.now = System::currentTimeMillis
        SmartDns.online = { DnsEnvironment.online() }
        SmartDns.clearCache()
    }

    private fun hooks(config: DnsConfig) {
        DnsEnvironment.ensureLoaded = { events += "load" }
        DnsEnvironment.settings = { events += "read"; config }
        DnsEnvironment.fallbackAllowed = { events += "flag"; true }
        DnsEnvironment.saveBypass = { saved += HashSet(it) }
        DnsEnvironment.log = { tag, line -> logs += tag to line }
    }

    @Test fun theDefaultsAreWhatTheAppGaveBeforeItWasSetUp() {
        // NetworkSettings before attach: nothing loaded, DnsConfig(), fallback allowed; Connectivity before start: online.
        DnsEnvironment.ensureLoaded()
        assertEquals(DnsConfig(), DnsEnvironment.settings())
        assertTrue(DnsEnvironment.fallbackAllowed())
        assertTrue(DnsEnvironment.online())
        DnsEnvironment.saveBypass(setOf("a.example"))
        DnsEnvironment.log("t", "m")
        assertTrue(SmartDns.online())
    }

    /**
     * The starting values themselves, in a fresh class loader (the tests here set every hook before each test). That
     * loader has its own Kotlin library, so its function values are called by reflection.
     */
    @Test fun theStartingValuesAreThoseOfTheAppBeforeStartUp() {
        val urls = listOf(DnsEnvironment::class.java, Unit::class.java, OkHttpClient::class.java, okio.Buffer::class.java)
            .map { it.protectionDomain.codeSource.location }.distinct().toTypedArray()
        URLClassLoader(urls, ClassLoader.getPlatformClassLoader()).use { loader ->
            val function0 = loader.loadClass("kotlin.jvm.functions.Function0")
            fun call(f: Any?): Any? = function0.getMethod("invoke").invoke(f)
            val env = loader.loadClass("dev.asfakul.yumeiro.network.DnsEnvironment")
            val instance = env.getField("INSTANCE").get(null)
            fun hook(name: String) = call(env.getMethod("get$name").invoke(instance))
            assertEquals("DnsConfig(provider=SYSTEM, transport=DOH, mode=FALLBACK, auto=true, fallback=false, quick=false)", hook("Settings").toString())
            assertEquals(true, hook("FallbackAllowed"))
            assertEquals(true, hook("Online"))
            // SmartDns asks the connection signal through the hook unless a test replaced it.
            val offline = java.lang.reflect.Proxy.newProxyInstance(loader, arrayOf(function0)) { _, m, _ -> if (m.name == "invoke") false else null }
            env.getMethod("setOnline", function0).invoke(instance, offline)
            val dns = loader.loadClass("dev.asfakul.yumeiro.network.SmartDns")
            assertEquals(false, call(dns.getMethod("getOnline").invoke(dns.getField("INSTANCE").get(null))))
        }
    }

    @Test fun eachLookupLoadsTheSettingsAndThenReadsThem() {
        hooks(DnsConfig(auto = false))
        SmartDns.system = Dns { events += "system:$it"; listOf(public) }
        assertEquals(listOf(public), SmartDns.lookup("Site.Example"))
        assertEquals(listOf("load", "read", "system:site.example"), events)
        assertEquals(DnsSource.SYSTEM, SmartDns.lastSourceFor("site.example"))
    }

    @Test fun anAlternativeInTheSettingsAnswers() {
        hooks(DnsConfig(DnsProvider.QUAD9, DnsTransport.DOT, DnsMode.ALWAYS))
        SmartDns.system = Dns { fail("system DNS asked"); emptyList() }
        SmartDns.alternativeOverride = { host, cfg -> events += "alt:$host:${cfg.provider}:${cfg.transport}"; listOf(alt) }
        assertEquals(listOf(alt), SmartDns.lookup("site.example"))
        assertEquals(listOf("load", "read", "alt:site.example:QUAD9:DOT"), events)
    }

    @Test fun theKillSwitchDecidesTheAutomaticFallback() {
        val config = DnsConfig(auto = false, fallback = true)
        SmartDns.system = Dns { throw UnknownHostException("$it: no address") }
        SmartDns.alternativeOverride = { _, cfg -> events += "alt:${cfg.provider}"; listOf(alt) }

        hooks(config)
        assertEquals(listOf(alt), SmartDns.lookup("site.example"))
        assertEquals(listOf("load", "read", "flag", "alt:CLOUDFLARE"), events)
        assertEquals(listOf(setOf("site.example")), saved) // one host the network refused: remembered and saved

        SmartDns.clearCache(); events.clear()
        hooks(config)
        DnsEnvironment.fallbackAllowed = { events += "flag"; false }
        try { SmartDns.lookup("site.example"); fail() } catch (_: UnknownHostException) { }
        assertEquals(listOf("load", "read", "flag"), events)
    }

    @Test fun theConnectionSignalStopsTheBypassWhenOffline() {
        hooks(DnsConfig())
        SmartDns.system = Dns { throw UnknownHostException(it) }
        SmartDns.alternativeOverride = { _, _ -> events += "alt"; listOf(alt) }
        DnsEnvironment.online = { false }
        try { SmartDns.lookup("site.example"); fail() } catch (_: UnknownHostException) { }
        assertFalse("alt" in events)
        DnsEnvironment.online = { true }
        assertEquals(listOf(alt), SmartDns.lookup("site.example"))
        assertEquals(listOf(setOf("site.example")), saved)
        assertTrue(SmartDns.isBypassed("site.example"))
    }

    @Test fun everyBlockedHostIsSavedAndOnlyOnce() {
        hooks(DnsConfig())
        assertTrue(SmartDns.markBlocked("A.example"))
        assertFalse(SmartDns.markBlocked("a.example"))
        assertTrue(SmartDns.markBlocked("b.example"))
        assertFalse(SmartDns.markBlocked("10.0.0.1"))
        assertFalse(SmartDns.markBlocked("nas.local"))
        assertEquals(listOf(setOf("a.example"), setOf("a.example", "b.example")), saved)
        // A failing save never breaks the lookup path (it was runCatching before too).
        DnsEnvironment.saveBypass = { throw IllegalStateException("disk") }
        assertTrue(SmartDns.markBlocked("c.example"))
    }

    /** A real request: the system answer refuses the connection, so the interceptor marks the host and retries once. */
    private fun bypassRun(config: DnsConfig, online: Boolean = true, allowed: Boolean = true): Result<Int> {
        val server = MockWebServer()
        server.start(InetAddress.getByName("127.0.0.2"), 0)
        try {
            server.enqueue(MockResponse.Builder().code(200).body("ok").build())
            hooks(config)
            DnsEnvironment.online = { online }
            DnsEnvironment.fallbackAllowed = { events += "flag"; allowed }
            var blocked = true
            // Nothing listens on 127.0.0.3: connection refused, the shape a DNS block leaves.
            SmartDns.system = Dns { listOf(InetAddress.getByAddress(it, byteArrayOf(127, 0, 0, 3))) }
            SmartDns.alternativeOverride = { host, _ ->
                if (blocked) throw UnknownHostException(host) else listOf(InetAddress.getByAddress(host, byteArrayOf(127, 0, 0, 2)))
            }
            DnsEnvironment.saveBypass = { saved += HashSet(it); blocked = false }
            val client = OkHttpClient.Builder().proxy(Proxy.NO_PROXY).dns(SmartDns).addInterceptor(AutoBypassInterceptor)
                .retryOnConnectionFailure(false).build()
            return runCatching {
                client.newCall(Request.Builder().url("http://site.example:${server.port}/").build()).execute().use { it.code }
            }
        } finally { server.close() }
    }

    @Test fun aRefusedSystemAddressIsRetriedOverTheBypass() {
        assertEquals(200, bypassRun(DnsConfig()).getOrThrow())
        assertEquals(listOf(setOf("site.example")), saved)
        assertEquals(listOf("AutoBypass" to "ConnectException on a system-resolved host: retrying over encrypted DNS"), logs)
    }

    @Test fun offlineNothingIsRetried() {
        val r = bypassRun(DnsConfig(), online = false)
        assertTrue(r.exceptionOrNull() is IOException)
        assertTrue(saved.isEmpty()); assertTrue(logs.isEmpty())
    }

    @Test fun theFallbackRetriesOnlyWhenTheKillSwitchAllowsIt() {
        val config = DnsConfig(auto = false, fallback = true)
        assertEquals(200, bypassRun(config).getOrThrow())
        assertEquals(1, logs.size)
        SmartDns.clearCache(); saved.clear(); logs.clear(); events.clear()
        val r = bypassRun(config, allowed = false)
        assertTrue(r.exceptionOrNull() is IOException)
        assertTrue(logs.isEmpty())
        assertTrue("flag" in events)
    }

    @Test fun anAlternativeInUseIsNeverRetried() {
        val r = bypassRun(DnsConfig(DnsProvider.CLOUDFLARE, auto = true))
        assertTrue(r.exceptionOrNull() is IOException)
        assertTrue(logs.isEmpty())
    }
}
