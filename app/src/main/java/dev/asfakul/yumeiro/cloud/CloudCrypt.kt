/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cloud

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * r53 item 27 (7): TDENC2, YTG Cloud's optional per-file encryption. XChaCha20-Poly1305 (HChaCha20 subkey + the
 * platform's ChaCha20-Poly1305) over 1 MiB chunks, so a file can be streamed and seeked without decrypting all of it.
 *
 * File = header ([HEADER] bytes: "TDENC2" 0x00 0x01, 16-byte salt, 4-byte PBKDF2 rounds, 16-byte nonce prefix), then
 * chunk i = ChaCha20-Poly1305 of up to [CHUNK] plaintext bytes (+16-byte tag). The nonce of chunk i is the prefix +
 * i (8 bytes, big-endian); the associated data is the header + a final-chunk flag, so chunks can't be reordered,
 * dropped or cut off. The key comes from the passphrase (PBKDF2-HMAC-SHA256). The passphrase is never stored.
 */
object CloudCrypt {
    const val CHUNK = 1024 * 1024
    const val TAG = 16
    const val HEADER = 8 + 16 + 4 + 16
    const val ROUNDS = 210_000
    private val MAGIC = byteArrayOf('T'.code.toByte(), 'D'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'C'.code.toByte(), '2'.code.toByte(), 0, 1)

    class Header(val salt: ByteArray, val rounds: Int, val noncePrefix: ByteArray) {
        fun bytes(): ByteArray = ByteBuffer.allocate(HEADER).put(MAGIC).put(salt).putInt(rounds).put(noncePrefix).array()
    }

    fun newHeader(random: SecureRandom = SecureRandom()): Header =
        Header(ByteArray(16).also(random::nextBytes), ROUNDS, ByteArray(16).also(random::nextBytes))

    /** The header at the start of [b], or null when it isn't a TDENC2 file. */
    fun readHeader(b: ByteArray): Header? {
        if (b.size < HEADER || !b.copyOfRange(0, 8).contentEquals(MAGIC)) return null
        val buf = ByteBuffer.wrap(b, 8, HEADER - 8)
        val salt = ByteArray(16).also { buf.get(it) }
        val rounds = buf.int
        if (rounds !in 10_000..10_000_000) return null
        return Header(salt, rounds, ByteArray(16).also { buf.get(it) })
    }

    fun key(passphrase: CharArray, h: Header): ByteArray {
        val spec = PBEKeySpec(passphrase, h.salt, h.rounds, 256)
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }

    fun encryptedSize(plain: Long): Long = HEADER + plain + chunks(plain) * TAG
    fun plainSize(encrypted: Long): Long {
        val body = encrypted - HEADER
        if (body <= 0) return 0
        val n = (body + CHUNK + TAG - 1) / (CHUNK + TAG)
        return body - n * TAG
    }
    fun chunks(plain: Long): Long = if (plain <= 0) 1 else (plain + CHUNK - 1) / CHUNK

    /** Chunk [index] of a [total]-byte plaintext, encrypted. */
    fun sealChunk(key: ByteArray, h: Header, index: Long, plain: ByteArray, last: Boolean): ByteArray =
        aead(Cipher.ENCRYPT_MODE, key, h, index, plain, last)

    /** Chunk [index] decrypted; throws when it was changed, moved or cut. */
    fun openChunk(key: ByteArray, h: Header, index: Long, sealed: ByteArray, last: Boolean): ByteArray =
        aead(Cipher.DECRYPT_MODE, key, h, index, sealed, last)

    private fun aead(mode: Int, key: ByteArray, h: Header, index: Long, data: ByteArray, last: Boolean): ByteArray {
        val nonce = ByteBuffer.allocate(24).put(h.noncePrefix).putLong(index).array()
        val aad = h.bytes() + byteArrayOf(if (last) 1 else 0)
        return xchacha(mode, key, nonce, data, aad)
    }

    /** AEAD_XChaCha20_Poly1305 (draft-irtf-cfrg-xchacha-03). */
    fun xchacha(mode: Int, key: ByteArray, nonce24: ByteArray, data: ByteArray, aad: ByteArray): ByteArray {
        require(key.size == 32 && nonce24.size == 24)
        val sub = hchacha20(key, nonce24.copyOfRange(0, 16))
        val iv = ByteArray(12).also { System.arraycopy(nonce24, 16, it, 4, 8) }
        val c = cipher()
        c.init(mode, SecretKeySpec(sub, "ChaCha20"), IvParameterSpec(iv))
        c.updateAAD(aad)
        return c.doFinal(data)
    }

    private fun cipher(): Cipher = runCatching { Cipher.getInstance("ChaCha20-Poly1305") }.getOrElse { Cipher.getInstance("ChaCha20/Poly1305/NoPadding") }

    /** True when this device can encrypt (ChaCha20-Poly1305 is in Android 9+; older TV boxes can't). */
    fun available(): Boolean = runCatching { cipher(); true }.getOrDefault(false)

    /** HChaCha20: the 32-byte subkey from [key] and a 16-byte nonce. */
    fun hchacha20(key: ByteArray, nonce16: ByteArray): ByteArray {
        val s = IntArray(16)
        s[0] = 0x61707865; s[1] = 0x3320646e; s[2] = 0x79622d32; s[3] = 0x6b206574
        val k = ByteBuffer.wrap(key).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 8) s[4 + i] = k.int
        val n = ByteBuffer.wrap(nonce16).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 4) s[12 + i] = n.int
        repeat(10) {
            qr(s, 0, 4, 8, 12); qr(s, 1, 5, 9, 13); qr(s, 2, 6, 10, 14); qr(s, 3, 7, 11, 15)
            qr(s, 0, 5, 10, 15); qr(s, 1, 6, 11, 12); qr(s, 2, 7, 8, 13); qr(s, 3, 4, 9, 14)
        }
        val out = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 4) out.putInt(s[i])
        for (i in 12 until 16) out.putInt(s[i])
        return out.array()
    }

    private fun qr(s: IntArray, a: Int, b: Int, c: Int, d: Int) {
        s[a] += s[b]; s[d] = Integer.rotateLeft(s[d] xor s[a], 16)
        s[c] += s[d]; s[b] = Integer.rotateLeft(s[b] xor s[c], 12)
        s[a] += s[b]; s[d] = Integer.rotateLeft(s[d] xor s[a], 8)
        s[c] += s[d]; s[b] = Integer.rotateLeft(s[b] xor s[c], 7)
    }
}
