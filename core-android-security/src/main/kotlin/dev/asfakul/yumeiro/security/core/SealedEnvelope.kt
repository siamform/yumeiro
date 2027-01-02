/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Restructure P1-7: the stored format of a sealed secret, moved unchanged from `security.SecretBox` (v2.7.3):
 * `"v1:"` + Base64 (standard alphabet, padded, no line breaks) of `iv (12 bytes) || ciphertext || GCM tag (16 bytes)`,
 * AES/GCM/NoPadding. Values written by every released version must keep opening, so nothing here may change.
 *
 * Pure JVM (no Android calls): the key and the Base64 codec are passed in, so the format is unit-tested on the JVM.
 * Both functions throw on any failure; [KeystoreSecretBox] turns that into null.
 */
object SealedEnvelope {
    const val PREFIX = "v1:"
    const val TRANSFORM = "AES/GCM/NoPadding"
    const val IV_BYTES = 12
    const val TAG_BITS = 128

    fun isSealed(stored: String): Boolean = stored.startsWith(PREFIX)

    /** Encrypts [plain] with a fresh IV chosen by the provider (the Keystore requires that). */
    fun seal(key: SecretKey, plain: String, encode: (ByteArray) -> String): String {
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key) }
        val out = c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + encode(out)
    }

    /**
     * Decrypts [stored]. Kept exactly as shipped: the payload must be longer than IV + tag, so a sealed empty string
     * does not open (open returns null for it). Changing that is a behaviour change, not part of the restructure.
     */
    fun open(key: SecretKey, stored: String, decode: (String) -> ByteArray): String {
        require(isSealed(stored))
        val raw = decode(stored.substring(PREFIX.length))
        require(raw.size > IV_BYTES + TAG_BITS / 8)
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, raw, 0, IV_BYTES))
        return String(c.doFinal(raw, IV_BYTES, raw.size - IV_BYTES), Charsets.UTF_8)
    }
}
