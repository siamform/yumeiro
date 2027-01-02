/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import dev.asfakul.yumeiro.DeviceClass
import dev.asfakul.yumeiro.diagnostics.DiagNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Restructure P2-9a (plan: "golden interceptor-order test"): the shared client's set-up is a contract (network
 * level-2 map). Five of its parts now come from `:core-network`; this pins every step of the builder, in order, so
 * the later moves (SmartDns, AppProxy, the client itself: P2-9b/c) can't reorder or drop one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NetworkClientOrderTest {
    private val client = NetworkClient.get(null)

    @Test fun applicationInterceptorsInOrder() {
        assertEquals(
            listOf<Any>(CrashSafeCalls, TmdbKey, AutoBypassInterceptor, DiagNetwork).map { it.javaClass.name },
            client.interceptors.map { it.javaClass.name },
        )
        listOf<Any>(CrashSafeCalls, TmdbKey, AutoBypassInterceptor, DiagNetwork).forEachIndexed { i, it -> assertSame(it, client.interceptors[i]) }
    }

    @Test fun networkInterceptorsInOrder() {
        assertEquals(2, client.networkInterceptors.size)
        assertSame(CrossHostCookies, client.networkInterceptors[0]) // before the jar: added cookies never cross sites
        assertSame(NetworkClient.cookies, client.networkInterceptors[1])
    }

    @Test fun dnsProxyTimeoutsAndLimits() {
        assertSame(SmartDns, client.dns)
        assertSame(AppProxy, client.proxySelector)
        assertSame(AppProxy, client.proxyAuthenticator)
        assertEquals(10_000, client.connectTimeoutMillis)
        assertEquals(30_000, client.readTimeoutMillis)
        assertTrue(client.followRedirects && client.followSslRedirects && client.retryOnConnectionFailure)
        val low = DeviceClass.lowEnd
        assertEquals(if (low) 16 else 32, client.dispatcher.maxRequests)
        assertEquals(if (low) 4 else 6, client.dispatcher.maxRequestsPerHost)
        assertSame("one client for the app", client, NetworkClient.get(null))
    }

    @Test fun loopbackAndNoRedirectClients() {
        val loop = NetworkClient.loopback()
        assertSame(java.net.Proxy.NO_PROXY, loop.proxy)
        assertTrue(loop.interceptors.isEmpty() && loop.networkInterceptors.isEmpty())
        assertEquals(60_000, loop.readTimeoutMillis)
        assertEquals(5_000, loop.connectTimeoutMillis)
        assertEquals(32, loop.dispatcher.maxRequests)
        assertEquals(16, loop.dispatcher.maxRequestsPerHost)
        val plain = NetworkClient.noRedirects(null)
        assertFalse(plain.followRedirects || plain.followSslRedirects)
        assertEquals(client.interceptors, plain.interceptors)
        assertEquals(client.networkInterceptors, plain.networkInterceptors)
    }
}
