/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.stats

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Restructure P2-12: ActivityLog reads the open profile's file name and "may it record" through two hooks the app
 * sets (MTApplication). Until they are set nothing is recorded; once set, both are read on every call.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivityLogHooksTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var prefsName: (Context, String) -> String
    private lateinit var paused: (Context) -> Boolean

    @Before fun keep() { prefsName = ActivityLog.prefsName; paused = ActivityLog.paused; ActivityLog.clear(ctx) }

    @After fun restore() { ActivityLog.clear(ctx); ActivityLog.prefsName = prefsName; ActivityLog.paused = paused }

    private fun saved(file: String): String? = ctx.getSharedPreferences(file, Context.MODE_PRIVATE).getString("days", null)

    @Test fun untilTheAppWiresItNothingIsRecorded() {
        assertTrue("paused by default", ActivityLog.paused(ctx))
        assertEquals("the default profile's file", "activity_log", ActivityLog.prefsName(ctx, "activity_log"))
        ActivityLog.addTime(ctx, music = true, deltaMs = 60_000L, flush = true)
        ActivityLog.addPlay(ctx, StatsMath.Kind.MUSIC)
        assertTrue(ActivityLog.days.value.isEmpty())
        assertNull(saved("activity_log"))
    }

    @Test fun recordingGoesToTheFileTheHookNames() {
        ActivityLog.prefsName = { _, name -> "$name@p7" }
        ActivityLog.paused = { false }
        ActivityLog.addTime(ctx, music = false, deltaMs = 120_000L, flush = true)
        val day = ActivityLog.days.value.single()
        assertEquals(ActivityLog.today(), day.epochDay)
        assertEquals(120_000L, day.videoMs)
        assertEquals(StatsMath.encode(ActivityLog.days.value), saved("activity_log@p7"))
        assertNull("not the default profile's file", saved("activity_log"))
    }

    @Test fun thePauseHookIsReadOnEveryCall() {
        var incognito = false
        ActivityLog.paused = { incognito }
        ActivityLog.addPlay(ctx, StatsMath.Kind.ONLINE)
        incognito = true
        ActivityLog.addPlay(ctx, StatsMath.Kind.ONLINE)
        ActivityLog.addTime(ctx, music = true, deltaMs = 60_000L)
        incognito = false
        ActivityLog.addPlay(ctx, StatsMath.Kind.YOUTUBE)
        val day = ActivityLog.days.value.single()
        assertEquals(1, day.plays[StatsMath.Kind.ONLINE.ordinal])
        assertEquals(1, day.plays[StatsMath.Kind.YOUTUBE.ordinal])
        assertEquals("nothing timed while paused", 0L, day.musicMs)
        assertFalse(ActivityLog.paused(ctx))
    }
}
