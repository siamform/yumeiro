/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import dev.asfakul.yumeiro.sources.ecosystem.RepoFormats
import dev.asfakul.yumeiro.sources.ecosystem.SkyStreamAdapter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * r48 item 18: a SkyStream plugin.json with `providers` (static feeds with their own baseUrl, or
 * dynamic ones that read `manifest.providerId`; shape from SkyStream's public DEVELOPER.md) gives one
 * source per entry. Before the fix build() threw "SkyStream sub-providers aren't supported yet".
 */
class SkyStreamSubProvidersTest {
    private fun obj(s: String) = RepoFormats.json.parseToJsonElement(s) as JsonObject
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content

    @Test fun staticSubProvidersEachGetTheirOwnBaseUrl() {
        val subs = SkyStreamAdapter.subManifests(obj("""{"packageName":"a.b","name":"Bundle","baseUrl":"https://fallback.example",
            "providers":[{"id":"f1","name":"Feed One","baseUrl":"https://feed1.example/p.m3u"},{"id":"f2","name":"Feed Two","baseUrl":"https://feed2.example/p.m3u"}]}"""))
        assertEquals(listOf("Feed One", "Feed Two"), subs.map { it.first })
        assertEquals(listOf("https://feed1.example/p.m3u", "https://feed2.example/p.m3u"), subs.map { it.second.s("baseUrl") })
        assertEquals(listOf("f1", "f2"), subs.map { it.second.s("providerId") })
        assertFalse(subs.any { it.second.containsKey("providers") })
    }

    @Test fun dynamicSubProvidersKeepTheRootBaseUrlAndGetProviderId() {
        val subs = SkyStreamAdapter.subManifests(obj("""{"packageName":"a.b","name":"Bundle","baseUrl":"https://api.example",
            "providers":[{"id":"FeedOne","name":"Feed One"},{"id":"FeedOne","name":"dup"},{"name":"no id"},{"id":"FeedTwo"}]}"""))
        assertEquals(listOf("Feed One", "FeedTwo"), subs.map { it.first })
        assertEquals(listOf("https://api.example", "https://api.example"), subs.map { it.second.s("baseUrl") })
        assertEquals(listOf("FeedOne", "FeedTwo"), subs.map { it.second.s("providerId") })
    }

    @Test fun aPlainPluginIsOneSourceWithoutProviderId() {
        val subs = SkyStreamAdapter.subManifests(obj("""{"packageName":"a.b","name":"Plain","domains":[{"url":"https://m1.example"}]}"""))
        assertEquals(1, subs.size)
        assertNull(subs.single().first)
        assertEquals("https://m1.example", subs.single().second.s("baseUrl"))
        assertNull(subs.single().second.s("providerId"))
    }
}
