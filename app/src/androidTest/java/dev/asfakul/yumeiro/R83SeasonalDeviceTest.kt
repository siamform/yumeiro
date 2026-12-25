/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.asfakul.yumeiro.ui.seasonal.SeasonMode
import dev.asfakul.yumeiro.ui.seasonal.SeasonalSettings
import dev.asfakul.yumeiro.ui.seasonal.SnowStats
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 22-Dec item 83 G: the real seasonal layer on a device. Theme On shows frost + snow + the greeting; the greeting
 * comes once a day; Snowfall off keeps the theme without snow; Off removes everything; a covered (paused) Home draws
 * no snow; the Settings card switches the mode; snow costs no more frame time than a one-dot redraw loop (the frame
 * guard steps it down otherwise). TV build: no snow, greeting yes. Log tag YuR83, "R83_RESULT PASS".
 */
@RunWith(AndroidJUnit4::class)
class R83SeasonalDeviceTest {
    @get:Rule(order = 0) val anim = AnimationsOnRule()
    @get:Rule(order = 1) val hang = HangDumpRule()
    @get:Rule(order = 2) val rule = createAndroidComposeRule<MainActivity>()
    private fun log(s: String) = Log.i("YuR83", s)
    private fun count(tag: String) = runCatching { rule.onAllNodesWithTag(tag, true).fetchSemanticsNodes().size }.getOrDefault(0)
    private val tv = Edition.isTv

    @After fun restore() {
        val c = rule.activity.applicationContext
        SeasonalSettings.setMode(c, SeasonMode.AUTO); SeasonalSettings.setSnow(c, true); SeasonalSettings.setMessage(c, true)
    }

    private fun show(paused: Boolean = false) {
        rule.runOnUiThread {
            rule.activity.setContent {
                dev.asfakul.yumeiro.ui.theme.MTPlayerTheme {
                    Box(Modifier.fillMaxSize()) {
                        dev.asfakul.yumeiro.ui.seasonal.SeasonalSnow(paused)
                        dev.asfakul.yumeiro.ui.seasonal.SeasonalGreetingHost(0.dp, paused)
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    /** Mean frame time (ms) of a loop that redraws one dot every frame for [ms]: the cost of any continuous redraw. */
    private fun baselineFrameMs(ms: Long): Float {
        var total = 0L
        var frames = 0
        rule.runOnUiThread {
            rule.activity.setContent {
                var t by remember { mutableLongStateOf(0L) }
                LaunchedEffect(Unit) {
                    var last = -1L
                    while (true) withFrameNanos { n -> if (last > 0) { total += n - last; frames++ }; last = n; t = n }
                }
                Canvas(Modifier.fillMaxSize()) { drawCircle(Color.White, 2f, Offset((t / 1_000_000 % 400).toFloat(), 40f)) }
            }
        }
        Thread.sleep(ms)
        return if (frames == 0) 0f else total / frames / 1_000_000f
    }

    @Test fun seasonalThemeSnowGreetingSwitches() {
        val c = rule.activity.applicationContext
        rule.waitForIdle()
        SeasonalSettings.setMode(c, SeasonMode.ON); SeasonalSettings.setSnow(c, true); SeasonalSettings.setMessage(c, true)
        SeasonalSettings.markGreeted(c, -1)
        SnowStats.reset()
        show()
        rule.waitUntil(10_000) { count("seasonal_frost") > 0 && count("seasonal_greeting") > 0 }
        if (!tv) rule.waitUntil(10_000) { count("snowfall") > 0 }
        FirstRun.shot("r83_on")
        log("on: frost=${count("seasonal_frost")} snow=${count("snowfall")} greeting=${count("seasonal_greeting")} tv=$tv lowEnd=${DeviceClass.lowEnd}")
        assertEquals("TV shows no snow, a phone does", if (tv) 0 else 1, count("snowfall"))

        // Frame cost: snow for 4 s against a one-dot redraw loop for 4 s.
        Thread.sleep(4_000)
        val snowMs = SnowStats.lastAvgFrameMs
        val steps = SnowStats.slowSteps
        val base = baselineFrameMs(4_000)
        log("frames: snow=${snowMs}ms (frames=${SnowStats.frames}, slowSteps=$steps) baseline=${base}ms")
        if (!tv) assertTrue("snow adds no frame cost ($snowMs ms vs $base ms) or the guard stepped it down ($steps)",
            snowMs <= base * 1.25f + 2f || steps > 0)

        // Shown once: opening Home again the same day shows no greeting.
        show()
        log("same day greeting=${count("seasonal_greeting")}")
        assertEquals("greeting at most once a day", 0, count("seasonal_greeting"))

        // Snowfall off: the theme (frost) stays, no snow.
        SeasonalSettings.setSnow(c, false)
        show()
        rule.waitUntil(5_000) { count("seasonal_frost") > 0 }
        assertEquals("Snowfall off draws no snow", 0, count("snowfall"))

        // Paused (a player covers Home): no snow even with it on.
        SeasonalSettings.setSnow(c, true)
        show(paused = true)
        assertEquals("no snow under a player", 0, count("snowfall"))

        // Off: nothing at all.
        SeasonalSettings.setMode(c, SeasonMode.OFF)
        SeasonalSettings.markGreeted(c, -1)
        show()
        log("off: frost=${count("seasonal_frost")} snow=${count("snowfall")} greeting=${count("seasonal_greeting")}")
        assertEquals(0, count("seasonal_frost") + count("snowfall") + count("seasonal_greeting"))

        // The Settings card: Seasonal theme > On.
        rule.runOnUiThread {
            rule.activity.setContent {
                dev.asfakul.yumeiro.ui.theme.MTPlayerTheme { Column(Modifier.height(600.dp)) { dev.asfakul.yumeiro.ui.screens.settings.SeasonalCard() } }
            }
        }
        rule.waitUntil(5_000) { count("seasonal_mode") > 0 }
        rule.onAllNodesWithTag("seasonal_mode", true)[0].performClick()
        rule.waitUntil(5_000) { count("seasonal_mode_on") > 0 }
        rule.onAllNodesWithTag("seasonal_mode_on", true)[0].performClick()
        rule.waitUntil(5_000) { SeasonalSettings.mode.value == SeasonMode.ON }
        FirstRun.shot("r83_settings")
        log("R83_RESULT PASS")
    }
}
