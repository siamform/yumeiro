/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import android.os.SystemClock
import okhttp3.Interceptor
import okhttp3.Response

/**
 * r48 item 30: network problems for the diagnostics log. A request that fails (no connection, timeout, TLS),
 * is refused or errors on the server (403, 429, 5xx), or takes over 10 s is noted with its host, the first part
 * of its path, the code and the time; never the query or headers. The same host and outcome once per 30 s.
 */
object DiagNetwork : Interceptor {
    private const val SLOW_MS = 10_000L

    /** Pure: what is worth a line for [code] after [ms] (null = nothing). */
    fun outcome(code: Int, ms: Long): String? = when {
        code == 403 -> "refused (HTTP 403)"
        code == 429 -> "rate limited (HTTP 429)"
        code >= 500 -> "server error (HTTP $code)"
        ms >= SLOW_MS -> "slow (${ms / 1000} s, HTTP $code)"
        else -> null
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val t0 = SystemClock.elapsedRealtime()
        val res = try {
            chain.proceed(req)
        } catch (e: java.io.IOException) {
            if (!chain.call().isCanceled()) runCatching {
                DiagLog.log(DiagLog.Cat.NETWORK, req.url.host, "${req.method} ${DiagLog.shortUrl(req.url.toString())} failed: ${e.javaClass.simpleName}${e.message?.let { " ($it)" } ?: ""}",
                    key = req.url.host + "|" + e.javaClass.name)
            }
            throw e
        }
        val ms = SystemClock.elapsedRealtime() - t0
        outcome(res.code, ms)?.let { what ->
            runCatching { DiagLog.log(DiagLog.Cat.NETWORK, req.url.host, "${req.method} ${DiagLog.shortUrl(req.url.toString())} $what", key = req.url.host + "|" + res.code) }
        }
        return res
    }
}
