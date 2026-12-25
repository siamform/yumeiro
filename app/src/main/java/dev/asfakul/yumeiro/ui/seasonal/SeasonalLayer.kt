/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.seasonal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import java.time.LocalDate
import kotlin.math.sin

/** Item 83 D: one flake, all values 0..1 of the screen (pure, seeded, so every launch looks the same). */
class Flake(val x: Float, val y: Float, val speed: Float, val radius: Float, val alpha: Float, val sway: Float, val phase: Float)

object SnowField {
    private const val SEED = 2512L

    fun make(count: Int, seed: Long = SEED): List<Flake> {
        val r = java.util.Random(seed)
        return List(count.coerceIn(0, SeasonRules.FLAKES_PHONE)) {
            Flake(
                x = r.nextFloat(), y = r.nextFloat(), speed = 0.035f + r.nextFloat() * 0.05f,
                radius = 1.2f + r.nextFloat() * 2.2f, alpha = 0.35f + r.nextFloat() * 0.4f,
                sway = 0.006f + r.nextFloat() * 0.014f, phase = r.nextFloat() * 6.283f,
            )
        }
    }

    /** Pure: where [f] is at [seconds], as 0..1 of the width / height (wraps from the bottom back to the top). */
    fun at(f: Flake, seconds: Float): Offset {
        val y = (f.y + f.speed * seconds) % 1.08f - 0.04f
        val x = f.x + sin(seconds * 0.6f + f.phase) * f.sway
        return Offset(x, y)
    }
}

/** Frame guard numbers (device test proof): frames drawn and how often the guard stepped the snow down. */
object SnowStats {
    @Volatile var frames: Long = 0
    @Volatile var slowSteps: Int = 0
    @Volatile var lastAvgFrameMs: Float = 0f
    fun reset() { frames = 0; slowSteps = 0; lastAvgFrameMs = 0f }
}

private const val GUARD_WINDOW = 90
private const val SLOW_FRAME_NS = 34_000_000L

/**
 * Item 83 D: GPU-friendly snow. A fixed, small set of flakes drawn as circles in one Canvas; the clock is read only in
 * the draw block, so a frame is a redraw (no recomposition, no layout). No pointer input, so taps and scrolls go
 * straight through. Runs only while the screen is RESUMED. If the mean frame over [GUARD_WINDOW] frames is slower
 * than ~30 fps, [onSlow] steps the flake count down (to none after three steps).
 */
@Composable
fun Snowfall(count: Int, modifier: Modifier = Modifier, onSlow: () -> Unit = {}) {
    if (count <= 0) return
    val flakes = remember(count) { SnowField.make(count) }
    var nanos by remember { mutableLongStateOf(0L) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(count, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var start = -1L
            var last = -1L
            var sum = 0L
            var n = 0
            while (true) {
                withFrameNanos { now ->
                    if (start < 0) start = now - nanos
                    if (last > 0) { sum += now - last; n++ }
                    last = now
                    nanos = now - start
                    SnowStats.frames++
                }
                if (n >= GUARD_WINDOW) {
                    val avg = sum / n
                    SnowStats.lastAvgFrameMs = avg / 1_000_000f
                    if (avg > SLOW_FRAME_NS) { SnowStats.slowSteps++; onSlow() }
                    sum = 0; n = 0
                }
            }
        }
    }
    Canvas(modifier.fillMaxSize().testTag("snowfall")) {
        val s = nanos / 1_000_000_000f
        val w = size.width
        val h = size.height
        val unit = density
        flakes.forEach { f ->
            val p = SnowField.at(f, s)
            drawCircle(Color.White.copy(alpha = f.alpha), radius = f.radius * unit, center = Offset(p.x * w, p.y * h))
        }
    }
}

/** Battery saver on or off, live (item 83 D). */
@Composable
fun rememberPowerSave(): Boolean {
    val context = LocalContext.current
    var on by remember { mutableStateOf(powerSave(context)) }
    DisposableEffect(context) {
        val r = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { on = powerSave(context) } }
        val ok = runCatching { context.registerReceiver(r, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)) }.isSuccess
        onDispose { if (ok) runCatching { context.unregisterReceiver(r) } }
    }
    return on
}

private fun powerSave(c: Context): Boolean =
    runCatching { (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode }.getOrDefault(false)

/** Whether the winter theme is on today (Auto by date, or the user's On / Off). */
@Composable
fun rememberSeasonActive(): Boolean {
    val context = LocalContext.current
    remember(context) { SeasonalSettings.load(context); true }
    val mode by SeasonalSettings.mode.collectAsState()
    return SeasonRules.active(mode, LocalDate.now())
}

/**
 * The snow for Home or the opening screen: the winter theme active, snow allowed here (not a TV, no Battery saver,
 * animations on, the user's Snowfall switch) and nothing covering the page ([paused]: a player or video is open).
 */
@Composable
fun SeasonalSnow(paused: Boolean, modifier: Modifier = Modifier) {
    val active = rememberSeasonActive()
    val snowOn by SeasonalSettings.snow.collectAsState()
    val env = SnowEnv(
        tv = dev.asfakul.yumeiro.Edition.isTv, lowEnd = dev.asfakul.yumeiro.DeviceClass.lowEnd, powerSave = rememberPowerSave(),
        reducedMotion = dev.asfakul.yumeiro.ui.components.reducedMotion(), snowOn = snowOn,
    )
    var slow by remember { mutableIntStateOf(0) }
    if (!active) return
    // A soft winter frost at the top edge (item 83 B): light, under the page's own chrome colours.
    Box(modifier.fillMaxWidth().height(200.dp).background(Brush.verticalGradient(listOf(FrostTint, Color.Transparent))).testTag("seasonal_frost"))
    if (!paused) Snowfall(SeasonRules.flakes(env, slow), modifier, onSlow = { slow++ })
}

private val FrostTint = Color(0xFFD8E8FF).copy(alpha = 0.10f)
private const val GREETING_SHOW_MS = 9_000L

/** Item 83 C: the seasonal greeting on Home, at most once a day; it never blocks a tap and closes by itself. */
@Composable
fun SeasonalGreetingHost(bottomInset: Dp, paused: Boolean) {
    val context = LocalContext.current
    val active = rememberSeasonActive()
    val messageOn by SeasonalSettings.message.collectAsState()
    val today = LocalDate.now()
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(active, messageOn, paused) {
        if (paused) { visible = false; return@LaunchedEffect }
        if (!SeasonRules.showGreeting(messageOn, active, SeasonalSettings.lastGreetingDay(context), today.toEpochDay())) return@LaunchedEffect
        SeasonalSettings.markGreeted(context, today.toEpochDay())
        visible = true
        kotlinx.coroutines.delay(GREETING_SHOW_MS)
        visible = false
    }
    if (!visible || paused) return
    // A plain Box (no pointer input), so everything around the card stays tappable.
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(true, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.padding(bottom = bottomInset + 14.dp)) {
            SeasonalGreetingCard(SeasonRules.greeting(today), onClose = { visible = false })
        }
    }
}

fun greetingText(g: SeasonGreeting): String = when (g) {
    SeasonGreeting.CHRISTMAS -> tr(R.string.greet_christmas, "Merry Christmas from Yumeiro")
    SeasonGreeting.NEW_YEAR -> tr(R.string.greet_new_year, "Happy New Year from Yumeiro")
    SeasonGreeting.HOLIDAYS -> tr(R.string.greet_holidays, "Happy Holidays from Yumeiro")
}

@Composable
fun SeasonalGreetingCard(g: SeasonGreeting, onClose: () -> Unit) {
    val p = dev.asfakul.yumeiro.ui.theme.LocalMtPalette.current
    Row(
        Modifier.widthIn(max = 420.dp).padding(horizontal = 16.dp).clip(dev.asfakul.yumeiro.ui.theme.yuRound(18))
            .background(dev.asfakul.yumeiro.ui.theme.LiquidGlass.fill(p, dev.asfakul.yumeiro.ui.theme.LiquidGlass.Level.CHROME))
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp).testTag("seasonal_greeting"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.AcUnit, null, tint = Color(0xFF9CC7FF), modifier = Modifier.size(18.dp))
        Text(greetingText(g), color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp).weight(1f, fill = false))
        IconButton(onClick = onClose, modifier = Modifier.testTag("seasonal_greeting_close")) {
            Icon(Icons.Filled.Close, tr(R.string.seasonal_close, "Close"), tint = p.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}
