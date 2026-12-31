/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import dev.asfakul.yumeiro.diagnostics.YuError.Kind
import dev.asfakul.yumeiro.diagnostics.YuError.Severity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import java.security.cert.CertificateException
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.net.ssl.SSLHandshakeException

/** Restructure P1-9 (rebuild ADR-0006, prompts 010-011): the two added kinds, and the 7 old ones unchanged. */
class YuErrorKindsTest {
    private fun k(t: Throwable) = YuError.kind(t)

    @Test fun keystoreAndCryptoErrorsAreSecurity() {
        assertEquals(Kind.SECURITY, k(KeyStoreException("AndroidKeyStore not available")))
        assertEquals(Kind.SECURITY, k(UnrecoverableKeyException("key yumeiro_secrets_v1")))
        assertEquals(Kind.SECURITY, k(InvalidKeyException("Key permanently invalidated")))
        assertEquals(Kind.SECURITY, k(AEADBadTagException("tag mismatch")))
        assertEquals(Kind.SECURITY, k(BadPaddingException("pad block corrupted")))
        assertEquals(Kind.SECURITY, k(ProviderException("Keystore operation failed")))
        // Wrapped: the decisive link is found along the cause chain.
        assertEquals(Kind.SECURITY, k(IllegalStateException("unseal", AEADBadTagException("x"))))
        assertEquals(Kind.SECURITY, k(IOException("read secrets", KeyStoreException("x"))))
    }

    @Test fun tlsStaysNetwork() {
        assertEquals(Kind.NETWORK, k(SSLHandshakeException("bad cert")))
        val handshake = SSLHandshakeException("chain").apply { initCause(CertificateException("expired")) }
        assertEquals(Kind.NETWORK, k(handshake))
        // A certificate error is TLS, not Keystore/crypto: it keeps its old label.
        assertEquals(Kind.UNKNOWN, k(CertificateException("expired")))
        assertEquals(Kind.NETWORK, k(IOException("fetch", CertificateException("expired"))))
    }

    @Test fun http429IsRateLimit() {
        assertEquals(Kind.RATE_LIMIT, k(IOException("HTTP 429")))
        assertEquals(Kind.RATE_LIMIT, k(RuntimeException("status=429 from tracker")))
        assertEquals(Kind.RATE_LIMIT, k(IllegalStateException("code 429")))
        assertEquals(Kind.RATE_LIMIT, k(IOException("Too Many Requests")))
        assertEquals(Kind.RATE_LIMIT, k(RuntimeException("sync", IOException("HTTP 429"))))
        // Not 429: other codes and numbers that only contain 429.
        assertEquals(Kind.NETWORK, k(IOException("HTTP 503")))
        assertEquals(Kind.AUTH, k(IOException("HTTP 401")))
        assertEquals(Kind.NETWORK, k(IOException("HTTP 4290")))
        assertEquals(Kind.UNKNOWN, k(IllegalStateException("item 14290 missing")))
    }

    @Test fun theSevenOldKindsAreUnchanged() {
        assertEquals(Kind.NETWORK, k(UnknownHostException("api.example.org")))
        assertEquals(Kind.PARSE, k(NumberFormatException("For input string: \"abc\"")))
        assertEquals(Kind.AUTH, k(IllegalStateException("Trakt said: invalid_grant")))
        assertEquals(Kind.STORAGE, k(IOException("write failed: ENOSPC (No space left on device)")))
        assertEquals(Kind.EXTENSION, YuError.kind(NullPointerException("ext"), isExtension = { true }))
        assertEquals(Kind.UNKNOWN, k(NullPointerException("x")))
        assertEquals(
            listOf("Network", "Parse", "Auth", "Player", "Extension", "Storage", "Unknown", "Security", "Rate limit"),
            Kind.entries.map { it.label },
        )
    }

    @Test fun severityOfTheNewKinds() {
        assertEquals(Severity.WARNING, YuError.of(IOException("HTTP 429"), uncaught = false).severity)
        assertEquals(Severity.ERROR, YuError.of(AEADBadTagException("x"), uncaught = false).severity)
        assertEquals(Severity.FATAL, YuError.of(AEADBadTagException("x"), uncaught = true).severity)
        assertEquals(Severity.FATAL, YuError.of(IOException("HTTP 429"), uncaught = true).severity)
        assertEquals("Security (error)", YuError.of(KeyStoreException("x"), uncaught = false).toString())
        assertEquals("Rate limit (warning)", YuError.of(IOException("HTTP 429"), uncaught = false).toString())
    }
}
