/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.CancellationException

/**
 * Restructure P2-9a: [PublicOnly] (SRC-2, script requests never reach the user's network) and [CrashSafeCalls] (r75,
 * a non-I/O error fails the call, never the app), pinned in the pure module against a real local server.
 */
class RequestSafetyTest {
    private val server = MockWebServer().apply { start() }

    @After fun tearDown() {
        PublicOnly.allowLoopbackForTests = false
        server.close()
    }

    private fun get(client: OkHttpClient, url: String = server.url("/").toString()) =
        client.newCall(Request.Builder().url(url).build()).execute()

    @Test fun publicOnlyRefusesLoopbackBeforeAnyByteIsSent() {
        val client = OkHttpClient.Builder().addNetworkInterceptor(PublicOnly).retryOnConnectionFailure(false).build()
        try {
            get(client).close()
            fail("a loopback request must be refused")
        } catch (e: IOException) {
            assertEquals(PublicOnly.MESSAGE, e.message)
        }
        assertEquals(0, server.requestCount)
        assertEquals("Blocked: private address", PublicOnly.MESSAGE)
    }

    @Test fun publicOnlyTestSwitchLetsOnlyLoopbackThrough() {
        assertFalse(PublicOnly.allowLoopbackForTests)
        PublicOnly.allowLoopbackForTests = true
        server.enqueue(MockResponse.Builder().body("ok").build())
        val client = OkHttpClient.Builder().addNetworkInterceptor(PublicOnly).build()
        get(client).use { assertEquals("ok", it.body.string()) }
        assertTrue(PublicOnly.isPrivate(InetAddress.getByName("192.168.1.2")))
        assertTrue(PublicOnly.isPrivate(InetAddress.getByName("127.0.0.1")))
        assertFalse(PublicOnly.isPrivate(InetAddress.getByName("8.8.8.8")))
    }

    @Test fun publicOnlyLetsAPublicAddressThrough() {
        // The route says 8.8.8.8 (what DNS answered); the socket factory lands the connection on the local server.
        server.enqueue(MockResponse.Builder().body("public").build())
        val local = InetSocketAddress(server.hostName, server.port)
        val sockets = object : javax.net.SocketFactory() {
            private fun redirected() = object : java.net.Socket() {
                override fun connect(endpoint: java.net.SocketAddress?, timeout: Int) = super.connect(local, timeout)
            }
            override fun createSocket() = redirected()
            override fun createSocket(host: String?, port: Int) = throw UnsupportedOperationException()
            override fun createSocket(host: String?, port: Int, la: InetAddress?, lp: Int) = throw UnsupportedOperationException()
            override fun createSocket(host: InetAddress?, port: Int) = throw UnsupportedOperationException()
            override fun createSocket(a: InetAddress?, p: Int, la: InetAddress?, lp: Int) = throw UnsupportedOperationException()
        }
        val client = OkHttpClient.Builder().addNetworkInterceptor(PublicOnly).socketFactory(sockets)
            .dns { listOf(InetAddress.getByName("8.8.8.8")) }.build()
        get(client, "http://public.example:${server.port}/").use { assertEquals("public", it.body.string()) }
        assertEquals(1, server.requestCount)
    }

    @Test fun publicOnlyTrustsTheUsersProxy() {
        // Through a proxy the socket address is the proxy's (here on loopback); the proxy is the user's choice.
        server.enqueue(MockResponse.Builder().body("via proxy").build())
        val client = OkHttpClient.Builder().addNetworkInterceptor(PublicOnly)
            .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(server.hostName, server.port))).build()
        get(client, "http://public.example/").use { assertEquals("via proxy", it.body.string()) }
        assertEquals(1, server.requestCount)
    }

    private fun throwing(t: Throwable) = Interceptor { throw t }

    @Test fun crashSafeCallsTurnsAnyErrorIntoIOExceptionWithTheCause() {
        val boom = IllegalStateException("bad extension")
        val client = OkHttpClient.Builder().addInterceptor(CrashSafeCalls).addInterceptor(throwing(boom)).build()
        try {
            get(client).close()
            fail("must throw")
        } catch (e: IOException) {
            assertEquals("bad extension", e.message)
            assertSame(boom, e.cause)
        }
        val noMessage = NullPointerException()
        val c2 = OkHttpClient.Builder().addInterceptor(CrashSafeCalls).addInterceptor(throwing(noMessage)).build()
        try {
            get(c2).close()
            fail("must throw")
        } catch (e: IOException) {
            assertEquals("NullPointerException", e.message)
            assertSame(noMessage, e.cause)
        }
        val io = IOException("net down")
        val c3 = OkHttpClient.Builder().addInterceptor(CrashSafeCalls).addInterceptor(throwing(io)).build()
        try {
            get(c3).close()
            fail("must throw")
        } catch (e: IOException) {
            assertSame(io, e)
        }
    }

    @Test fun cancellationStaysCancellationOnTheCallersThreadOnly() {
        val cancel = CancellationException("scope cancelled")
        val client = OkHttpClient.Builder().addInterceptor(CrashSafeCalls).addInterceptor(throwing(cancel)).build()
        try {
            get(client).close()
            fail("must throw")
        } catch (e: CancellationException) {
            assertSame(cancel, e)
        }
        // On OkHttp's own async threads ("OkHttp …") it becomes an IOException, so the dispatcher thread never dies.
        val seen = java.util.concurrent.LinkedBlockingQueue<Any>()
        client.newCall(Request.Builder().url(server.url("/")).build()).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) { seen.put(e) }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) { seen.put(response) }
        })
        val got = seen.poll(10, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue("got $got", got is IOException && got.message == "call cancelled" && got.cause === cancel)
    }
}
