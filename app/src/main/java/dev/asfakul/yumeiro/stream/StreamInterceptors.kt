/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stream

import android.content.Context
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

/**
 * Per-stream HTTP clients for the player. Online extensions often sign every video request
 * (tokens, Authorization, rotating cookies) through their own OkHttp interceptor; without it hosts
 * answer 401/403. A stream registered here plays through a client with those interceptors.
 */
object StreamInterceptors {
    /** Most recently used last. ST-05 (prompt 031): the old trim took "the first keys" of a ConcurrentHashMap, which has
     *  no order, so the URL just registered could be the one dropped; now the least recently used go first. */
    private val byUrl = object : LinkedHashMap<String, List<Interceptor>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Interceptor>>?): Boolean =
            (size > MAX).also { if (it) eldest?.key?.let { k -> clients.remove(k) } }
    }
    private val clients = ConcurrentHashMap<String, OkHttpClient>()
    internal const val MAX = 24

    fun register(url: String, interceptors: List<Interceptor>) {
        synchronized(byUrl) {
            clients.remove(url)
            if (interceptors.isEmpty()) byUrl.remove(url) else byUrl[url] = interceptors
        }
    }

    /** A plain check: it does not count as use, so it never changes which stream goes first. */
    fun has(url: String?): Boolean = url != null && synchronized(byUrl) { byUrl.containsKey(url) }

    /** Client for [url]: the app client plus the stream's interceptors, or [base] when none. */
    fun clientFor(url: String?, base: OkHttpClient): OkHttpClient {
        val list = url?.let { synchronized(byUrl) { byUrl[it] } } ?: return base
        return clients.getOrPut(url) { base.newBuilder().apply { list.forEach { addInterceptor(it) } }.build() }
    }

    internal fun clear() { synchronized(byUrl) { byUrl.clear(); clients.clear() } }
}
