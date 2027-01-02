/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

import dev.asfakul.yumeiro.diagnostics.YuError.Kind
import dev.asfakul.yumeiro.diagnostics.YuError.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.security.KeyStoreException

/** Restructure P1-9: the shared user-facing message format (rebuild ADR-0006 decision 2, default table). */
class UserMessageTest {
    @Test fun defaultTableMatchesTheAdr() {
        val expected = mapOf(
            Kind.NETWORK to RecoveryAction.RETRY,
            Kind.PARSE to RecoveryAction.SWITCH_SOURCE,
            Kind.AUTH to RecoveryAction.SIGN_IN,
            Kind.PLAYER to RecoveryAction.SWITCH_SOURCE,
            Kind.EXTENSION to RecoveryAction.SWITCH_SOURCE,
            Kind.STORAGE to RecoveryAction.OPEN_SETTINGS,
            Kind.SECURITY to RecoveryAction.OPEN_SETTINGS,
            Kind.RATE_LIMIT to RecoveryAction.RETRY,
            Kind.UNKNOWN to RecoveryAction.RETRY,
        )
        assertEquals(Kind.entries.toSet(), expected.keys)
        for ((kind, action) in expected) {
            val m = YuError.Typed(kind, Severity.ERROR).toUserMessage()
            val key = kind.name.lowercase()
            assertEquals(kind, m.type)
            assertEquals(Severity.ERROR, m.severity)
            assertEquals("error_${key}_title", m.title)
            assertEquals("error_${key}_body", m.body)
            assertEquals(action, m.recoveryAction)
            assertEquals("error_action_${action.name.lowercase()}", m.recoveryLabel)
        }
    }

    @Test fun fromARealError() {
        val m = YuError.of(IOException("HTTP 429"), uncaught = false).toUserMessage()
        assertEquals(UserMessage(Kind.RATE_LIMIT, Severity.WARNING, "error_rate_limit_title", "error_rate_limit_body", "error_action_retry", RecoveryAction.RETRY), m)
        val s = YuError.of(KeyStoreException("x"), uncaught = false).toUserMessage()
        assertEquals("error_security_title", s.title)
        assertEquals(RecoveryAction.OPEN_SETTINGS, s.recoveryAction)
    }

    @Test fun noneHasNoLabel() {
        assertNull(UserMessages.labelFor(RecoveryAction.NONE))
        assertEquals("error_action_sign_in", UserMessages.labelFor(RecoveryAction.SIGN_IN))
    }

    @Test fun theCauseNeverReachesTheMessage() {
        val secret = "token=abc123"
        val m = YuError.of(IOException("HTTP 429 $secret"), uncaught = false).toUserMessage()
        val all = listOf(m.title, m.body, m.recoveryLabel.orEmpty()).joinToString()
        assertEquals(false, all.contains(secret))
    }
}
