/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator
import javax.crypto.spec.SecretKeySpec

/**
 * Restructure P1-7: the `v1:` format of sealed secrets must stay readable (rebuild features/security.md, migration
 * contract). JVM AES stands in for the Keystore key; java.util.Base64's basic codec is the same RFC 4648 encoding as
 * android.util.Base64 NO_WRAP (standard alphabet, padded, no line breaks).
 */
class SealedEnvelopeTest {
    private val enc: (ByteArray) -> String = { Base64.getEncoder().encodeToString(it) }
    private val dec: (String) -> ByteArray = { Base64.getDecoder().decode(it) }
    private val fixedKey = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")

    /** Made outside Kotlin (Python cryptography AESGCM, key 0..31, IV 100..111): proves the shipped layout is read. */
    private val golden = "v1:ZGVmZ2hpamtsbW5vMW6zAxCbObNKDTSNtEiIYdF/v3/01sWQ/U8j15ejPTJx"

    @Test fun opensAValueInTheShippedFormat() {
        assertEquals("yumeiro-token-✓", SealedEnvelope.open(fixedKey, golden, dec))
    }

    @Test fun roundTripsWithAFreshIvEachTime() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val a = SealedEnvelope.seal(key, "trakt-refresh-token", enc)
        val b = SealedEnvelope.seal(key, "trakt-refresh-token", enc)
        assertTrue(a.startsWith("v1:"))
        assertNotEquals(a, b)
        assertEquals("trakt-refresh-token", SealedEnvelope.open(key, a, dec))
        assertEquals("trakt-refresh-token", SealedEnvelope.open(key, b, dec))
        // iv 12 + ciphertext 19 + tag 16 bytes, Base64 without line breaks
        assertEquals(12 + 19 + 16, dec(a.removePrefix("v1:")).size)
        assertFalse(a.contains('\n'))
    }

    @Test fun constantsAreTheShippedOnes() {
        assertEquals("v1:", SealedEnvelope.PREFIX)
        assertEquals("AES/GCM/NoPadding", SealedEnvelope.TRANSFORM)
        assertEquals(12, SealedEnvelope.IV_BYTES)
        assertEquals(128, SealedEnvelope.TAG_BITS)
        assertEquals("yumeiro_secrets_v1", KeystoreAliases.SEALED_STORE)
        assertEquals("yumeiro_lock_v1", KeystoreAliases.LOCK)
        assertEquals("AndroidKeyStore", KeystoreAliases.KEYSTORE)
    }

    @Test fun isSealedLooksAtThePrefixOnly() {
        assertTrue(SealedEnvelope.isSealed(golden))
        assertTrue(SealedEnvelope.isSealed("v1:"))
        assertFalse(SealedEnvelope.isSealed("plain-token"))
        assertFalse(SealedEnvelope.isSealed("V1:abc"))
    }

    @Test(expected = AEADBadTagException::class)
    fun tamperedValueDoesNotOpen() {
        val raw = dec(golden.removePrefix("v1:"))
        raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 1).toByte()
        SealedEnvelope.open(fixedKey, "v1:" + enc(raw), dec)
    }

    @Test(expected = AEADBadTagException::class)
    fun wrongKeyDoesNotOpen() {
        SealedEnvelope.open(SecretKeySpec(ByteArray(32), "AES"), golden, dec)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsealedValueIsRejected() {
        SealedEnvelope.open(fixedKey, "plain-token", dec)
    }

    @Test(expected = IllegalArgumentException::class)
    fun tooShortIsRejected() {
        SealedEnvelope.open(fixedKey, "v1:" + enc(ByteArray(20)), dec)
    }

    /** Shipped behaviour, kept: a sealed empty string (iv + tag only, 28 bytes) is not opened. */
    @Test(expected = IllegalArgumentException::class)
    fun sealedEmptyStringDoesNotOpen() {
        SealedEnvelope.open(fixedKey, "v1:ZGVmZ2hpamtsbW5vYJvVD2rXbfZl8Ei6jF/XBg==", dec)
    }
}
