/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.service

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.ref.WeakReference

/**
 * SV-01: the process-wide music player outlives whoever built it. When the session service built it first, a
 * listener kept that `PlaybackService` (the `context` argument) for the life of the process. The player may keep
 * only the application context.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerKeepsNoCallerContextTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()

    @Before fun coldProcess() = PlaybackService.forgetSharedPlayerForTest()
    @After fun forget() = PlaybackService.forgetSharedPlayerForTest()

    @Test fun theBuilderContextIsNotKept() {
        val (player, ref) = build()
        repeat(GC_TRIES) {
            if (ref.get() == null) return@repeat
            System.gc()
            Thread.sleep(GC_PAUSE_MS)
        }
        assertNotNull(player)
        assertNull("the shared player still holds the context that built it", ref.get())
    }

    /** In its own frame, so no local of the test keeps the caller's context. */
    private fun build(): Pair<Any, WeakReference<Context>> {
        val caller = object : ContextWrapper(app) {}
        val player = PlaybackService.getOrCreatePlayer(caller)
        return player to WeakReference(caller)
    }

    private companion object {
        const val GC_TRIES = 20
        const val GC_PAUSE_MS = 50L
    }
}
