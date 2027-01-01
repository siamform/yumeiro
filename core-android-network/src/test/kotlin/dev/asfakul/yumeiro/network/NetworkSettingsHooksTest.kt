/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLClassLoader

/**
 * Restructure P2-9c: NetworkSettings is in :core-android-network and reads :app's two kill switches through hooks
 * :app sets at start-up. Plain JUnit, no Android calls. The saved-prefs behaviour stays tested in :app under
 * Robolectric (DnsSettingsRaceTest, Own7CloudflareDefaultTest, Nbug6FallbackTest, DefaultDnsBudgetTest and others),
 * which also checks the start-up wiring, because those tests switch the flags through FeatureFlags.
 */
class NetworkSettingsHooksTest {
    private val fallbackDefault = NetworkSettings.dnsFallbackFlag
    private val cloudflareDefault = NetworkSettings.cloudflareDefaultFlag

    @After fun restore() {
        NetworkSettings.dnsFallbackFlag = fallbackDefault
        NetworkSettings.cloudflareDefaultFlag = cloudflareDefault
        NetworkSettings.resetForTests()
    }

    /** Without an attached app the kill switch is not asked and the fallback is allowed, as before the move. */
    @Test fun withoutAnAppTheFallbackIsAllowedAndTheFlagIsNotAsked() {
        NetworkSettings.resetForTests()
        var asked = 0
        NetworkSettings.dnsFallbackFlag = { asked++; false }
        assertTrue(NetworkSettings.fallbackAllowed())
        assertTrue(DnsEnvironment.fallbackAllowed())
        assertEquals(0, asked)
    }

    /** The starting hooks are the flags' own defaults (DNS_FALLBACK on, CLOUDFLARE_DEFAULT_DNS off), in a fresh loader. */
    @Test fun theStartingHooksAreTheFlagDefaults() {
        val urls = listOf(
            NetworkSettings::class.java, DnsEnvironment::class.java, Unit::class.java,
            kotlinx.coroutines.flow.MutableStateFlow::class.java, okhttp3.OkHttpClient::class.java, okio.Buffer::class.java,
            android.content.Context::class.java,
        ).map { it.protectionDomain.codeSource.location }.distinct().toTypedArray()
        URLClassLoader(urls, platformLoader()).use { loader ->
            val settings = loader.loadClass("dev.asfakul.yumeiro.network.NetworkSettings")
            val instance = settings.getField("INSTANCE").get(null)
            val function1 = loader.loadClass("kotlin.jvm.functions.Function1")
            // A Context without running a constructor (android.jar's throw "Stub!"); the hooks never call it.
            val unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            val context = unsafe.javaClass.getMethod("allocateInstance", Class::class.java)
                .invoke(unsafe, loader.loadClass("android.content.ContextWrapper"))
            fun hook(name: String): Any? =
                function1.getMethod("invoke", Any::class.java).invoke(settings.getMethod("get$name").invoke(instance), context)
            assertEquals(true, hook("DnsFallbackFlag"))
            assertEquals(false, hook("CloudflareDefaultFlag"))
        }
    }

    /**
     * The JVM's platform class loader (Java 9+), found by reflection: an Android module's unit tests compile against
     * android.jar, whose ClassLoader has no getPlatformClassLoader (CI 53139200511), but run on the JDK, which has it.
     */
    private fun platformLoader(): ClassLoader = ClassLoader::class.java.getMethod("getPlatformClassLoader").invoke(null) as ClassLoader
}
