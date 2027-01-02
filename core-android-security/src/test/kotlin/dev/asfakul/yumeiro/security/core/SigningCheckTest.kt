/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Restructure P2-6: the signing check moved from the app's IntegrityGuard, unchanged. Plain JUnit. */
class SigningCheckTest {
    // Made outside Kotlin (python3, the app build's masking: c xor ((key + i * 7) and 0xFF)), key from versionCode 20702.
    private val digest = "51ad8668aded8d3a886a8f0c007369799b00ae49d0cd2e281437921e1e01831b"
    private val key = 60
    private val masked = intArrayOf(
        9, 114, 43, 53, 96, 105, 80, 85, 21, 31, 231, 237, 168, 243, 173, 196, 148, 139, 140, 160, 240, 169, 230, 190,
        212, 219, 197, 202, 54, 62, 57, 44, 37, 65, 26, 1, 89, 90, 114, 116, 48, 107, 1, 13, 66, 18, 76, 189, 189, 167,
        169, 150, 145, 157, 135, 216, 245, 174, 226, 232, 216, 212, 223, 151,
    )

    @Test fun theMaskedDigestUnmasksToTheBuildsValue() {
        assertEquals(digest, SigningCheck.expectedDigest(masked, key))
        assertEquals("", SigningCheck.expectedDigest(IntArray(0), key))
    }

    @Test fun aDebugBuildIsNeverFlaggedAndReadsNoDigests() {
        var read = false
        assertEquals(SigningCheck.Status.DEVELOPMENT, SigningCheck.status(true, digest) { read = true; listOf("x") })
        assertFalse("debug builds do not read the signer", read)
    }

    @Test fun noOfficialKeyBakedInIsDevelopment() {
        assertEquals(SigningCheck.Status.DEVELOPMENT, SigningCheck.status(false, "") { listOf(digest) })
        assertEquals(SigningCheck.Status.DEVELOPMENT, SigningCheck.status(false, digest.dropLast(1)) { listOf(digest) })
    }

    @Test fun theOfficialSignerIsOfficialAndAnyOtherIsNot() {
        assertEquals(SigningCheck.Status.OFFICIAL, SigningCheck.status(false, digest) { listOf(digest) })
        assertEquals(SigningCheck.Status.OFFICIAL, SigningCheck.status(false, digest) { listOf("0".repeat(64), digest) })
        assertEquals(SigningCheck.Status.UNOFFICIAL, SigningCheck.status(false, digest) { listOf("0".repeat(64)) })
        assertEquals("upper case is another digest", SigningCheck.Status.UNOFFICIAL,
            SigningCheck.status(false, digest) { listOf(digest.uppercase()) })
    }

    @Test fun unreadableSignersAreUnofficial() {
        assertEquals(SigningCheck.Status.UNOFFICIAL, SigningCheck.status(false, digest) { emptyList() })
        assertEquals(SigningCheck.Status.UNOFFICIAL, SigningCheck.status(false, digest) { error("no package info") })
    }
}
