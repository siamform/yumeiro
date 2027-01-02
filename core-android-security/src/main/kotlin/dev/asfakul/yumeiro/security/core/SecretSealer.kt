/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

/**
 * Restructure P1-7: token storage contract. Features seal a secret (account token, API key) before it reaches
 * preferences and open it when they read it back. Today the app's `security.SecretBox` implements it by delegating to
 * [KeystoreSecretBox]; in Phase 2 features receive this interface instead of the object.
 */
interface SecretSealer {
    /** True when [stored] is in the sealed format (it may still fail to open). */
    fun isSealed(stored: String): Boolean

    /** The sealed form, or null if the Keystore is unavailable (callers must not fall back to plaintext). */
    fun seal(plain: String): String?

    /** The plaintext, or null if [stored] can't be decrypted (wrong key, tampered or corrupt). */
    fun open(stored: String): String?
}
