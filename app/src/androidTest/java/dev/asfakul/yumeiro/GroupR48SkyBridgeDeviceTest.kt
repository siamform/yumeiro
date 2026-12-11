/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.sources.ecosystem.ScriptRuntime
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * r48 item 18 (device runs 48822435803 / 48822442524: all 21 real SkyStream plugins failed in ~5 ms with
 * "TypeError: circular reference"): a plugin.js whose last statement is an object that refers to itself still
 * answers getHome, on the real QuickJS engine.
 */
@RunWith(AndroidJUnit4::class)
class GroupR48SkyBridgeDeviceTest {
    @Test fun aPluginEndingWithASelfReferringObjectStillAnswers() = runBlocking<Unit> {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val js = """
            function getHome(cb) { cb({ success: true, data: { "Trending": [ new MultimediaItem({ title: "A", url: "https://x/a", type: "movie" }) ] } }); }
            var registry = { name: manifest.name || "r48" }; registry.self = registry;
            globalThis.__r48 = registry
        """.trimIndent()
        val out = ScriptRuntime.call(
            ctx, "r48_sky_bridge", listOf(ScriptRuntime.Module("plugin", java.io.File(ctx.cacheDir, "r48.sky"), raw = true, code = js)),
            "plugin", "getHome", "[]", invoker = "__invokeSky",
            globals = mapOf("manifest" to "{\"name\":\"R48\",\"baseUrl\":\"https://x\"}"), preludes = listOf("sky_runtime.js"),
        )
        Log.i("MTDeviceTest", "R48_18_BRIDGE $out")
        assertEquals(1, ((out as JsonObject)["Trending"] as JsonArray).size)
        Log.i("MTDeviceTest", "R48_18_BRIDGE_RESULT PASS")
    }
}
