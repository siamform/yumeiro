/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

/**
 * Restructure P2-6: the signing check of the app's `security.IntegrityGuard`, moved unchanged. It decides whether the
 * running APK is an official build. The app passes its build facts (debug, the masked digest and key from BuildConfig)
 * and reads the signer digests; the rules live here.
 */
object SigningCheck {
    enum class Status { OFFICIAL, DEVELOPMENT, UNOFFICIAL }

    /**
     * The expected signing-certificate SHA-256 (hex) from the build's masked form: character i is
     * `masked[i] xor ((key + i * 7) and 0xFF)`. This is obfuscation, not secrecy: a certificate digest is public.
     */
    fun expectedDigest(masked: IntArray, key: Int): String =
        masked.mapIndexed { i, b -> (b xor ((key + i * 7) and 0xFF)).toChar() }.joinToString("")

    /**
     * The verdict:
     * - A debug build is never flagged: DEVELOPMENT.
     * - A build without a 64-character expected digest has no official key baked in: DEVELOPMENT.
     * - Otherwise the APK is OFFICIAL when one of its signer digests is the expected one. It is UNOFFICIAL when none
     *   matches, or when the digests can't be read; [signerDigests] is not called for debug builds, and a
     *   failure there counts as no digests.
     */
    fun status(debug: Boolean, expected: String, signerDigests: () -> List<String>): Status = when {
        debug || expected.length != 64 -> Status.DEVELOPMENT
        runCatching(signerDigests).getOrDefault(emptyList()).any { it == expected } -> Status.OFFICIAL
        else -> Status.UNOFFICIAL
    }
}
