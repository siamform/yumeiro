/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.ConnectException

/**
 * Restructure P2-9d-2c: AppProxy is in :core-android-network and reads :app's two kill switches and its error words
 * through hooks :app sets at start-up. Plain JUnit, no Android calls. The saved-settings, WebView and proxy behaviour
 * stays tested in :app (AppProxyTest under Robolectric, ProxyDeviceTest on a device), which also runs the app's hooks.
 */
class AppProxyHooksTest {
    private val proxyDefault = AppProxy.proxyFlag
    private val reachDefault = AppProxy.reachFirstFlag
    private val wordsDefault = AppProxy.friendlyError
    private val cfg = AppProxy.Config(AppProxy.Type.HTTP, "10.0.0.2", 3128)

    @After fun restore() {
        AppProxy.proxyFlag = proxyDefault
        AppProxy.reachFirstFlag = reachDefault
        AppProxy.friendlyError = wordsDefault
    }

    /** The starting hooks are the flags' own defaults (APP_PROXY on, PROXY_REACH_FIRST on), and any other failure is the fallback. */
    @Test fun theStartingHooksAreTheFlagDefaults() {
        assertEquals(true, reachDefault())
        assertEquals("no answer", wordsDefault(IOException("x"), "no answer"))
        assertEquals("no answer", AppProxy.message(IOException("reset"), cfg))
    }

    /** PROXY_REACH_FIRST on: a connect failure naming port 407xx is "couldn't reach", never "wants a login". */
    @Test fun reachFirstDecidesByTheExceptionType() {
        AppProxy.reachFirstFlag = { true }
        assertEquals("couldn't reach the proxy 10.0.0.2:3128.", AppProxy.message(ConnectException("Failed to connect to /127.0.0.1:40712"), cfg))
    }

    /** PROXY_REACH_FIRST off: the old order, where any "407" reads as a login answer. */
    @Test fun reachFirstOffIsTheOldOrder() {
        AppProxy.reachFirstFlag = { false }
        assertEquals("the proxy wants a login (or the login is wrong).", AppProxy.message(ConnectException("Failed to connect to /127.0.0.1:40712"), cfg))
    }

    /** Any other failure goes to the app's words, with "no answer" as the fallback, on both paths. */
    @Test fun otherFailuresUseTheAppsWords() {
        var seen: Pair<Throwable, String>? = null
        AppProxy.friendlyError = { e, fallback -> seen = e to fallback; "app words" }
        val e = IOException("reset")
        AppProxy.reachFirstFlag = { true }
        assertEquals("app words", AppProxy.message(e, cfg))
        assertEquals(e to "no answer", seen)
        AppProxy.reachFirstFlag = { false }
        seen = null
        assertEquals("app words", AppProxy.message(e, cfg))
        assertEquals(e to "no answer", seen)
    }
}
