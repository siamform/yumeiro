/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Restructure P1-7: the redaction rules moved from CrashLog.scrub; same output for the same input. */
class RedactionTest {
    private fun s(x: String) = Redaction.scrub(x)

    @Test fun shippedCases() {
        // The two cases of app round2/CrashLogTest.scrub, which keeps running against CrashLog.scrub.
        assertEquals("GET https://x.io/a?… failed", s("GET https://x.io/a?key=1&b=2 failed"))
        assertEquals("password=…", s("password=hunter2"))
    }

    @Test fun queryStringsGo() {
        assertEquals("https://cdn.example.org/v/1.m3u8?…", s("https://cdn.example.org/v/1.m3u8?sig=abc&exp=9"))
        assertEquals("http://a.b/c?… then", s("http://a.b/c?x=1 then"))
        assertEquals("https://a.b/c#frag", s("https://a.b/c#frag"))
    }

    @Test fun emailsGo() {
        assertEquals("signed in as <email> ok", s("signed in as someone.name+tag@mail.example.com ok"))
    }

    @Test fun secretValuesGo() {
        assertEquals("token=… next", s("token=eyJhbGciOi next"))
        assertEquals("API_KEY=…", s("API_KEY=sk-123"))
        assertEquals("Auth=…&page=2", s("Auth=abc&page=2"))
        assertEquals("client_secret=…", s("client_secret=zzz"))
    }

    @Test fun ordinaryTextStays() {
        val t = "Player error 2004 at 00:12:31 on Pixel 8 (API 36)"
        assertEquals(t, s(t))
        assertEquals("", s(""))
    }
}
