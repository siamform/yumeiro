/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import dev.asfakul.yumeiro.l10n.Tr
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Restructure P2-9b: the app side of :core-network's DNS code. The app's text gives, in English, exactly the
 * module's English (the `tr` English is kept equal to values/strings.xml by L10nGuardTest, so the three match), and
 * the app objects set the module's hooks the first time they are used.
 */
class DnsAppHooksTest {
    @After fun tearDown() {
        DnsText.active = DnsText.English
        Connectivity.overrideForTests(true)
        NetworkSettings.resetForTests()
    }

    @Test fun theAppsTextInEnglishIsTheModulesEnglish() {
        Tr.reset() // the English source text, as before start-up
        DnsProvider.entries.forEach { assertEquals(it.englishLabel, DnsTextTr.label(it)) }
        DnsTransport.entries.forEach {
            assertEquals(it.englishLabel, DnsTextTr.label(it))
            assertEquals(it.englishDescription, DnsTextTr.description(it))
        }
        DnsMode.entries.forEach { assertEquals(it.englishLabel, DnsTextTr.label(it)) }
        listOf(true, false).forEach { assertEquals(DnsText.English.systemSummary(it), DnsTextTr.systemSummary(it)) }
    }

    @Test fun theShownTextIsTheAppsOnceSet() {
        DnsText.active = DnsTextTr
        assertEquals(DnsTextTr.label(DnsTransport.DOT), DnsTransport.DOT.label)
        assertEquals(DnsTextTr.systemSummary(true), DnsConfig().summary)
    }

    @Test fun theSettingsReachTheModule() {
        val cfg = DnsConfig(DnsProvider.GOOGLE, DnsTransport.PLAIN, DnsMode.ALWAYS, auto = false)
        NetworkSettings.setForTests(cfg)
        assertEquals(cfg, DnsEnvironment.settings())
        assertEquals(NetworkSettings.dns.value, DnsEnvironment.settings())
        NetworkSettings.resetForTests()
        assertEquals(DnsConfig(), DnsEnvironment.settings())
        assertTrue(DnsEnvironment.fallbackAllowed()) // no context attached: allowed, as before
        DnsEnvironment.ensureLoaded() // nothing attached: nothing to load, as before
    }

    @Test fun theConnectionSignalReachesTheModule() {
        Connectivity.overrideForTests(false)
        assertFalse(DnsEnvironment.online())
        assertFalse(SmartDns.online())
        Connectivity.overrideForTests(true)
        assertTrue(DnsEnvironment.online())
    }
}
