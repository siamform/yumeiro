/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLClassLoader

/**
 * Restructure P2-9b: the DNS choices moved from :app's NetworkSettings.kt unchanged. Their values are pinned here as
 * they were (the names are saved in the user's prefs, so a rename or reorder would lose the saved choice), and their
 * text now comes from [DnsText.active].
 */
class DnsTypesTest {
    @After fun english() { DnsText.active = DnsText.English }

    @Test fun providersAreUnchanged() {
        val all = DnsProvider.entries.map { listOf(it.name, it.englishLabel, it.primaryIp, it.bootstrap, it.dohUrl, it.tlsHost) }
        assertEquals(
            listOf(
                listOf("SYSTEM", "System DNS", "", emptyList<String>(), null, null),
                listOf("CLOUDFLARE", "Cloudflare", "1.1.1.1", listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001"),
                    "https://cloudflare-dns.com/dns-query", "cloudflare-dns.com"),
                listOf("QUAD9", "Quad9", "9.9.9.9", listOf("9.9.9.9", "149.112.112.112", "2620:fe::fe", "2620:fe::9"),
                    "https://dns.quad9.net/dns-query", "dns.quad9.net"),
                listOf("GOOGLE", "Google", "8.8.8.8", listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844"),
                    "https://dns.google/dns-query", "dns.google"),
                listOf("ADGUARD", "AdGuard", "94.140.14.14", listOf("94.140.14.14", "94.140.15.15", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff"),
                    "https://dns.adguard-dns.com/dns-query", "dns.adguard-dns.com"),
            ),
            all,
        )
    }

    @Test fun transportsAndModesAreUnchanged() {
        assertEquals(
            listOf(
                Triple("DOH", "DNS over HTTPS", "Encrypted, port 443 — works on most networks"),
                Triple("DOT", "DNS over TLS", "Encrypted, port 853 — may be blocked on some networks"),
                Triple("PLAIN", "Plain DNS", "Unencrypted UDP port 53 — fastest, visible to the network"),
            ),
            DnsTransport.entries.map { Triple(it.name, it.englishLabel, it.englishDescription) },
        )
        assertEquals(
            listOf("FALLBACK" to "Only when system DNS fails", "ALWAYS" to "Always use it"),
            DnsMode.entries.map { it.name to it.englishLabel },
        )
    }

    @Test fun theDefaultsAreUnchanged() {
        val c = DnsConfig()
        assertEquals(listOf(DnsProvider.SYSTEM, DnsTransport.DOH, DnsMode.FALLBACK), listOf(c.provider, c.transport, c.mode))
        assertEquals(listOf(true, false, false), listOf(c.auto, c.fallback, c.quick))
        assertFalse(c.usesAlternative)
        DnsProvider.entries.forEach { assertEquals(it.name, it != DnsProvider.SYSTEM, DnsConfig(provider = it).usesAlternative) }
    }

    @Test fun englishUntilTheAppSetsItsText() {
        assertSame(DnsText.English, DnsText.active)
        DnsProvider.entries.forEach { assertEquals(it.englishLabel, it.label) }
        DnsTransport.entries.forEach { assertEquals(it.englishLabel, it.label); assertEquals(it.englishDescription, it.description) }
        DnsMode.entries.forEach { assertEquals(it.englishLabel, it.label) }
        assertEquals("System DNS · auto bypass for blocked sites", DnsConfig().summary)
        assertEquals("System DNS", DnsConfig(auto = false).summary)
        assertEquals(
            "Quad9 (9.9.9.9) · DNS over TLS · always use it",
            DnsConfig(DnsProvider.QUAD9, DnsTransport.DOT, DnsMode.ALWAYS).summary,
        )
    }

    /**
     * [DnsText.English] implements the interface whose companion holds the text in use; a stored starting value made
     * the two class initialisers wait on each other, and touching [DnsText.English] first left the text null (caught by
     * this module's first run). Each start order, in a fresh class loader so nothing is initialised yet.
     */
    @Test fun theTextIsSetWhicheverClassStartsFirst() {
        val urls = arrayOf(DnsText::class.java.protectionDomain.codeSource.location, Unit::class.java.protectionDomain.codeSource.location)
        val pkg = "dev.asfakul.yumeiro.network."
        for (first in listOf("DnsText\$English", "DnsText", "DnsProvider", "DnsConfig")) {
            URLClassLoader(urls, ClassLoader.getPlatformClassLoader()).use { loader ->
                Class.forName(pkg + first, true, loader)
                val companion = loader.loadClass(pkg + "DnsText").getField("Companion").get(null)
                val active = companion.javaClass.getMethod("getActive").invoke(companion)
                assertEquals(first, pkg + "DnsText\$English", active?.javaClass?.name)
                val system = loader.loadClass(pkg + "DnsProvider").getField("SYSTEM").get(null)
                assertEquals(first, "System DNS", system.javaClass.getMethod("getLabel").invoke(system))
            }
        }
    }

    @Test fun everyShownTextComesFromTheActiveText() {
        DnsText.active = object : DnsText {
            override fun label(provider: DnsProvider) = "p:${provider.name}"
            override fun label(transport: DnsTransport) = "t:${transport.name}"
            override fun description(transport: DnsTransport) = "d:${transport.name}"
            override fun label(mode: DnsMode) = "M:${mode.name}"
            override fun systemSummary(auto: Boolean) = "s:$auto"
        }
        DnsProvider.entries.forEach { assertEquals("p:${it.name}", it.label) }
        DnsTransport.entries.forEach { assertEquals("t:${it.name}", it.label); assertEquals("d:${it.name}", it.description) }
        DnsMode.entries.forEach { assertEquals("M:${it.name}", it.label) }
        assertEquals("s:true", DnsConfig().summary)
        assertEquals("s:false", DnsConfig(auto = false).summary)
        // With an alternative resolver the summary is built from the labels (the mode in lower case), as before.
        assertEquals("p:GOOGLE (8.8.8.8) · t:PLAIN · m:fallback", DnsConfig(DnsProvider.GOOGLE, DnsTransport.PLAIN).summary)
        assertTrue(DnsConfig(DnsProvider.GOOGLE, auto = true).summary.startsWith("p:GOOGLE"))
    }
}
