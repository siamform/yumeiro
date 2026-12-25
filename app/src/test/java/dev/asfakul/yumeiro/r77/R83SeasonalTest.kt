/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r77

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.profiles.Profiles
import dev.asfakul.yumeiro.ui.seasonal.SeasonGreeting
import dev.asfakul.yumeiro.ui.seasonal.SeasonMode
import dev.asfakul.yumeiro.ui.seasonal.SeasonRules
import dev.asfakul.yumeiro.ui.seasonal.SeasonalSettings
import dev.asfakul.yumeiro.ui.seasonal.SnowEnv
import dev.asfakul.yumeiro.ui.seasonal.SnowField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** 22-Dec item 83: seasonal theme dates, switches, snow limits and the once-a-day greeting. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class R83SeasonalTest {
    private val c: Context = ApplicationProvider.getApplicationContext()
    private fun d(m: Int, day: Int) = LocalDate.of(2026, m, day)
    private val phone = SnowEnv(tv = false, lowEnd = false, powerSave = false, reducedMotion = false, snowOn = true)

    @Test fun seasonIsDecemberFirstToJanuarySixth() {
        assertFalse(SeasonRules.inSeason(d(11, 30)))
        assertTrue(SeasonRules.inSeason(d(12, 1)))
        assertTrue(SeasonRules.inSeason(d(12, 25)))
        assertTrue(SeasonRules.inSeason(LocalDate.of(2027, 1, 6)))
        assertFalse(SeasonRules.inSeason(LocalDate.of(2027, 1, 7)))
        assertFalse(SeasonRules.inSeason(d(7, 15)))
    }

    @Test fun modeAutoOnOff() {
        assertTrue(SeasonRules.active(SeasonMode.AUTO, d(12, 25)))
        assertFalse(SeasonRules.active(SeasonMode.AUTO, d(7, 15)))
        assertTrue(SeasonRules.active(SeasonMode.ON, d(7, 15)))
        assertFalse(SeasonRules.active(SeasonMode.OFF, d(12, 25)))
        assertEquals(SeasonMode.AUTO, SeasonMode.of(null))
        assertEquals(SeasonMode.OFF, SeasonMode.of("off"))
    }

    @Test fun greetingByDate() {
        assertEquals(SeasonGreeting.CHRISTMAS, SeasonRules.greeting(d(12, 25)))
        assertEquals(SeasonGreeting.NEW_YEAR, SeasonRules.greeting(d(12, 31)))
        assertEquals(SeasonGreeting.NEW_YEAR, SeasonRules.greeting(LocalDate.of(2027, 1, 1)))
        assertEquals(SeasonGreeting.HOLIDAYS, SeasonRules.greeting(d(12, 10)))
    }

    @Test fun snowRespectsTvBatteryMotionSwitchAndLowEnd() {
        assertEquals(SeasonRules.FLAKES_PHONE, SeasonRules.flakes(phone, 0))
        assertEquals(SeasonRules.FLAKES_LOW_END, SeasonRules.flakes(phone.copy(lowEnd = true), 0))
        assertEquals(0, SeasonRules.flakes(phone.copy(tv = true), 0))
        assertEquals(0, SeasonRules.flakes(phone.copy(powerSave = true), 0))
        assertEquals(0, SeasonRules.flakes(phone.copy(reducedMotion = true), 0))
        assertEquals(0, SeasonRules.flakes(phone.copy(snowOn = false), 0))
        // The frame guard halves the snow, then stops it.
        assertEquals(SeasonRules.FLAKES_PHONE / 2, SeasonRules.flakes(phone, 1))
        assertEquals(0, SeasonRules.flakes(phone, 3))
        assertEquals(0, SeasonRules.flakes(phone.copy(lowEnd = true), 2))
    }

    @Test fun greetingAtMostOncePerDay() {
        assertTrue(SeasonRules.showGreeting(messageOn = true, active = true, lastShownDay = 10, today = 11))
        assertFalse(SeasonRules.showGreeting(messageOn = true, active = true, lastShownDay = 11, today = 11))
        assertFalse(SeasonRules.showGreeting(messageOn = false, active = true, lastShownDay = 10, today = 11))
        assertFalse(SeasonRules.showGreeting(messageOn = true, active = false, lastShownDay = 10, today = 11))
    }

    @Test fun flakesAreStableSparseAndOnScreen() {
        val a = SnowField.make(36)
        val b = SnowField.make(36)
        assertEquals(a.map { it.x }, b.map { it.x })
        assertEquals(SeasonRules.FLAKES_PHONE, SnowField.make(500).size)
        for (s in listOf(0f, 3.3f, 61f, 3600f)) a.forEach { f ->
            val p = SnowField.at(f, s)
            assertTrue(p.y >= -0.05f && p.y <= 1.05f)
            assertTrue(p.x >= -0.05f && p.x <= 1.05f)
        }
    }

    @Test fun switchesPersistPerProfile() {
        SeasonalSettings.setMode(c, SeasonMode.OFF)
        SeasonalSettings.setSnow(c, false)
        SeasonalSettings.setMessage(c, false)
        SeasonalSettings.load(c)
        assertEquals(SeasonMode.OFF, SeasonalSettings.mode.value)
        assertFalse(SeasonalSettings.snow.value)
        assertFalse(SeasonalSettings.message.value)
        SeasonalSettings.setMode(c, SeasonMode.AUTO); SeasonalSettings.setSnow(c, true); SeasonalSettings.setMessage(c, true)
        SeasonalSettings.markGreeted(c, 7)
        assertEquals(7L, SeasonalSettings.lastGreetingDay(c))
        assertTrue("seasonal" in Profiles.SCOPED_PREFS)
    }
}
