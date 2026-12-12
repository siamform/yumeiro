/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.ExtensionManager
import dev.asfakul.yumeiro.online.ExtensionReview
import dev.asfakul.yumeiro.online.ExtensionScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * r50 items 2, 3, 5 (owner: "the 'Nothing harmful found, but some things are worth knowing' warning is annoying;
 * verification should be automatic like competitors; extensions must update automatically").
 *
 * Real CloudStream extensions from their authors (StreamPlay, CineStream, ... see [ExtensionCompatDeviceTest]) are
 * installed the way the user's own Install / Update button does it ([ExtensionReview.Mode.ALWAYS]) with the review
 * popup host on screen. Before r50 every one of them stopped at the review popup (any level, "worth knowing"
 * included). Now only a dangerous first install may ask; a "worth knowing" file and an update that adds nothing
 * dangerous install without a popup. Log tag YuR50Ext.
 */
@RunWith(AndroidJUnit4::class)
class GroupR50ExtensionQuietDeviceTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val keys = mutableListOf<String>()

    @After fun tidy() {
        ExtensionReview.answer(false)
        ExtensionReview.hostAttached = false
        runBlocking { keys.forEach { runCatching { ExtensionManager.uninstall(ctx, it) } } }
    }

    @Test fun installAndUpdateWithoutTheWorthKnowingPopup() = runBlocking<Unit> {
        ExtensionManager.start(ctx); ExtensionManager.ensureLoaded(ctx)
        ExtensionReview.attach(ctx)
        ExtensionReview.hostAttached = true
        val asked = mutableListOf<String>()
        var installed = 0
        for (round in listOf("install", "update")) for ((name, url) in ExtensionCompatDeviceTest.EXTENSIONS) {
            val job = async(Dispatchers.IO) { runCatching { ExtensionManager.installFromUrl(ctx, url, ExtensionReview.Mode.ALWAYS) } }
            // Answer any popup so the install can't hang; record what it asked about.
            while (!job.isCompleted) {
                val p = ExtensionReview.pending.value
                if (p != null) {
                    val danger = p.report.level == ExtensionScanner.Level.DANGER
                    Log.i(TAG, "R50_EXT_ASK $round $name level=${p.report.level} findings=${p.report.findings.map { it.title }}")
                    if (!(round == "install" && danger)) asked += "$round $name (${p.report.level}: ${p.report.findings.map { it.title }})"
                    ExtensionReview.answer(true)
                }
                delay(100)
            }
            val r = job.await()
            r.onSuccess { if (round == "install") { installed++; keys += it.key } }
            r.onFailure { t ->
                if (generateSequence(t) { it.cause }.any { it is IOException }) Log.w(TAG, "$name: download failed: $t")
                else asked += "$round $name failed: ${t.message}"
            }
            Log.i(TAG, "R50_EXT $round $name ok=${r.isSuccess}")
        }
        assumeTrue("nothing could be downloaded (no network)", installed > 0)
        Log.i(TAG, "R50_EXT_RESULT installed=$installed asked=$asked")
        assertTrue("popups that shouldn't appear: $asked", asked.isEmpty())
    }

    private companion object { const val TAG = "YuR50Ext" }
}
