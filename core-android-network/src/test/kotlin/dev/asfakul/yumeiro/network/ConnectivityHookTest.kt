/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLClassLoader

/**
 * Restructure P2-9c: Connectivity and ModernTls live in :core-android-network. Plain JUnit, no Android calls: the
 * signal reaches :core-network's DNS code through DnsEnvironment from the first use, and the saved key is unchanged.
 * The Android behaviour (ConnectivityManager, Conscrypt) stays tested in :app (ConnectivityLostTest,
 * R58WireGuardConfigTest) and on devices.
 */
class ConnectivityHookTest {
    @After fun online() = Connectivity.overrideForTests(true)

    @Test fun startsOnlineAndTheDnsHookReadsTheSignal() {
        assertTrue(Connectivity.online.value)
        assertTrue(DnsEnvironment.online())
        Connectivity.overrideForTests(false)
        assertFalse(Connectivity.online.value)
        assertFalse(DnsEnvironment.online())
        Connectivity.overrideForTests(true)
        assertTrue(DnsEnvironment.online())
    }

    /**
     * The starting value itself, in a fresh class loader (the other tests change it): online, as before the first
     * network callback, and the DNS hook sees it from the first use. That loader has its own Kotlin library, so the
     * values are read by reflection.
     */
    @Test fun aFreshProcessStartsOnlineAndTheHookIsSetOnFirstUse() {
        val urls = listOf(
            Connectivity::class.java, DnsEnvironment::class.java, Unit::class.java,
            kotlinx.coroutines.flow.MutableStateFlow::class.java, okhttp3.OkHttpClient::class.java, okio.Buffer::class.java,
            android.net.ConnectivityManager::class.java,
        ).map { it.protectionDomain.codeSource.location }.distinct().toTypedArray()
        URLClassLoader(urls, platformLoader()).use { loader ->
            val env = loader.loadClass("dev.asfakul.yumeiro.network.DnsEnvironment")
            val envInstance = env.getField("INSTANCE").get(null)
            val function0 = loader.loadClass("kotlin.jvm.functions.Function0")
            fun envOnline(): Any? = function0.getMethod("invoke").invoke(env.getMethod("getOnline").invoke(envInstance))
            val conn = loader.loadClass("dev.asfakul.yumeiro.network.Connectivity")
            val connInstance = conn.getField("INSTANCE").get(null)
            val flow = conn.getMethod("getOnline").invoke(connInstance)
            val stateFlow = loader.loadClass("kotlinx.coroutines.flow.StateFlow")
            assertEquals(true, stateFlow.getMethod("getValue").invoke(flow))
            conn.getMethod("overrideForTests", Boolean::class.javaPrimitiveType).invoke(connInstance, false)
            assertEquals(false, envOnline())
        }
    }

    @Test fun modernTlsKeepsItsSavedKeyAndStartsNotInstalled() {
        assertEquals("tls_conscrypt", ModernTls.KEY)
        assertFalse(ModernTls.installed)
    }

    /**
     * The JVM's platform class loader (Java 9+), found by reflection: an Android module's unit tests compile against
     * android.jar, whose ClassLoader has no getPlatformClassLoader (CI 53139200511), but run on the JDK, which has it.
     */
    private fun platformLoader(): ClassLoader = ClassLoader::class.java.getMethod("getPlatformClassLoader").invoke(null) as ClassLoader
}
