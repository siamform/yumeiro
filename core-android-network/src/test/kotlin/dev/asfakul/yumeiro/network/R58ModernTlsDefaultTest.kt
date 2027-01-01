/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * r58 item 33: modern TLS (Conscrypt) is on by default only where the platform's own TLS is old (Android 9 and older).
 * Restructure P2-9e: moved unchanged from R58WireGuardConfigTest (now in :feature-wireguard), next to ModernTls.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class R58ModernTlsDefaultTest {
    @Test fun modernTlsIsOffByDefaultFromAndroid10() = assertFalse(ModernTls.defaultOn())

    @Test @Config(sdk = [28]) fun modernTlsIsOnByDefaultOnAndroid9AndOlder() = assertTrue(ModernTls.defaultOn())
}
