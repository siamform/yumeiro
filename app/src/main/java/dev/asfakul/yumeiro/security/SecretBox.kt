/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security

import dev.asfakul.yumeiro.security.core.KeystoreSecretBox
import dev.asfakul.yumeiro.security.core.SecretSealer

/**
 * Encrypts small secrets (account tokens, API keys) before they reach SharedPreferences.
 *
 * Restructure P1-7: the Keystore code lives in `:core-android-security` ([KeystoreSecretBox], alias
 * `yumeiro_secrets_v1`, format `v1:` + base64(iv || ciphertext+tag), both unchanged). This object stays so its callers
 * don't change in Phase 1; in Phase 2 features get [SecretSealer] instead.
 */
object SecretBox : SecretSealer by KeystoreSecretBox()
