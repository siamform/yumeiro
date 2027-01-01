/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * r48 item 30: which responses [DiagNetwork] writes to the diagnostics log. Moved from `:app` `r48/DiagLogTest` with the
 * class (restructure P2-10e); the boundaries are new. Plain JUnit: `outcome` touches no Android class.
 */
class DiagNetworkTest {
    @Test fun networkOutcomes() {
        assertNull(DiagNetwork.outcome(200, 300))
        assertNull(DiagNetwork.outcome(404, 300))
        assertEquals("refused (HTTP 403)", DiagNetwork.outcome(403, 10))
        assertEquals("server error (HTTP 503)", DiagNetwork.outcome(503, 10))
        assertEquals("slow (12 s, HTTP 200)", DiagNetwork.outcome(200, 12_400))
    }

    @Test fun boundaries() {
        assertEquals("rate limited (HTTP 429)", DiagNetwork.outcome(429, 10))
        assertEquals("server error (HTTP 500)", DiagNetwork.outcome(500, 10))
        assertNull(DiagNetwork.outcome(499, 10))
        assertNull(DiagNetwork.outcome(200, 9_999))
        assertEquals("slow (10 s, HTTP 200)", DiagNetwork.outcome(200, 10_000))
    }

    @Test fun theCodeWinsOverSlowness() {
        assertEquals("refused (HTTP 403)", DiagNetwork.outcome(403, 60_000))
        assertEquals("server error (HTTP 502)", DiagNetwork.outcome(502, 60_000))
        assertEquals("slow (60 s, HTTP 404)", DiagNetwork.outcome(404, 60_000))
    }
}
