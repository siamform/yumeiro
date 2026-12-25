/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * r75 crash audit: OkHttp hands an [IOException] to the caller of an async call (`enqueue`, which NiceHttp, Coil and
 * the extensions use), but re-throws anything else on its own dispatcher thread, where nothing can catch it and the
 * whole app stops. Installed first, so it sees what every later interceptor throws (ours, NiceHttp's, an extension's).
 * The call fails with an [IOException] that keeps the real error as its cause; the app keeps running.
 */
object CrashSafeCalls : Interceptor {
    @Suppress("TooGenericExceptionCaught", "RethrowCaughtException")
    override fun intercept(chain: Interceptor.Chain): Response = try {
        chain.proceed(chain.request())
    } catch (e: IOException) {
        throw e
    } catch (t: Throwable) {
        throw IOException("${t.javaClass.simpleName} in a network call", t)
    }
}
