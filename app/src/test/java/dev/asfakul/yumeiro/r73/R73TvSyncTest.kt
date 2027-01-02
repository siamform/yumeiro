/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r73

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import dev.asfakul.yumeiro.sync.TvSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * r73 item 57 (StreamLah #6): phone → TV extension sync by QR on the home network. Restructure P2-15: the protocol's
 * tests (a–e) moved with TvSync to `:feature-tvsync` (TvSyncTest); the QR, address and TgQr tests stay here (app code).
 */
@RunWith(RobolectricTestRunner::class)
class R73TvSyncTest {
    private val key = ByteArray(32) { it.toByte() }

    @Test fun f_qrReadsBack() {
        val text = TvSync.format(TvSync.Code("192.168.0.10", 47391, TvSync.newKey(), "TV"))
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 400, 400, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H, EncodeHintType.MARGIN to 1))
        val px = IntArray(m.width * m.height) { i -> if (m[i % m.width, i / m.width]) 0xFF101418.toInt() else -1 }
        val read = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(m.width, m.height, px)))).text
        assertEquals(text, read)
        assertNotNull(TvSync.parse(read))
    }

    /** TV api34 emulator (run 51585560081): the address pick must not need a site-local one, and never the loopback. */
    @Test fun theTvAddressIsAReachableIpv4() {
        fun a(vararg b: Int) = java.net.InetAddress.getByAddress(b.map { it.toByte() }.toByteArray())
        val pick = dev.asfakul.yumeiro.sync.TvSyncLink::pickAddress
        assertEquals("192.168.1.20", pick(listOf(a(127, 0, 0, 1), a(169, 254, 3, 4), a(100, 70, 1, 2), a(192, 168, 1, 20))))
        assertEquals("100.70.1.2", pick(listOf(a(127, 0, 0, 1), a(100, 70, 1, 2))))
        assertEquals("10.0.2.15", pick(listOf(a(10, 0, 2, 15))))
        assertEquals(null, pick(listOf(a(127, 0, 0, 1), a(169, 254, 3, 4))))
    }

    /** The TV page drew its code with the Telegram-only QR helper and showed no QR (TV api34, run 51592845637). */
    @Test fun theTvCodeIsDrawnAsAQr() {
        val text = TvSync.format(TvSync.Code("10.0.2.15", 47391, key, "Android TV"))
        val m = dev.asfakul.yumeiro.online.telegram.td.TgQr.syncMatrix(text, 600)
        assertNotNull("a pairing code becomes a QR", m)
        val w = m!!.width; val h = m.height
        val px = IntArray(w * h) { i -> if (m[i % w, i / w]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val read = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(w, h, px)))).text
        assertEquals("and reads back as the same code", text, read)
        assertNull("anything else is not drawn", dev.asfakul.yumeiro.online.telegram.td.TgQr.syncMatrix("https://example.com", 600))
        assertNull("the Telegram helper still draws Telegram links only", dev.asfakul.yumeiro.online.telegram.td.TgQr.matrix(text, 600))
    }
}
