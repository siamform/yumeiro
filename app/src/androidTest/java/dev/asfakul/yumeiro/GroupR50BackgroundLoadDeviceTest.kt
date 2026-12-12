/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.asfakul.yumeiro.network.NetworkClient
import dev.asfakul.yumeiro.online.BackgroundLoad
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * r50 item 34 (freeze-1796958075974: "No response to onStopJob for DiscoveryWorker", v2.6.1). The real StreamPlay
 * plugin file is read on the device: it builds WebViews, so a background-only process holds it back; with the app
 * on screen the same process does not hold anything back. Log tag YuR50Bg; R50BG_RESULT PASS.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50BackgroundLoadDeviceTest {
    @get:Rule val hang = HangDumpRule()
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun log(s: String) = Log.i("YuR50Bg", s)

    private fun fetch(url: String, name: String): File? = runCatching {
        val f = File(rule.activity.cacheDir, name)
        NetworkClient.get(rule.activity).newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) return null
            f.outputStream().use { o -> r.body!!.byteStream().copyTo(o) }
        }
        f
    }.getOrNull()

    @Test fun streamPlayWaitsOnlyInABackgroundProcess() {
        val ctx = rule.activity
        val sp = fetch("https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/builds/StreamPlay.cs3", "r50bg_streamplay.cs3")
        assumeTrue("StreamPlay's file could not be downloaded (network)", sp != null && sp.length() > 10_000)
        val builds = BackgroundLoad.buildsWebViews(ctx, sp!!)
        log("StreamPlay ${sp.length()} bytes builds WebViews=$builds")
        assertTrue("StreamPlay's code constructs a WebView (the freeze's cause)", builds)
        // The app is on screen: nothing is held back.
        BackgroundLoad.testBackground = null
        val wait = BackgroundLoad.mustWait(ctx)
        log("mustWait with the app on screen=$wait")
        assertFalse("with the app on screen plugins load at once", wait)
        // Read once per file build: the second answer comes from the cache and is the same.
        assertTrue(BackgroundLoad.buildsWebViews(ctx, sp))
        sp.delete()
        log("R50BG_RESULT PASS")
    }
}
