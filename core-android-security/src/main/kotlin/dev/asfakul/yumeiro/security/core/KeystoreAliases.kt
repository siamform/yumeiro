/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

/**
 * Restructure P1-7: the Android Keystore aliases Yumeiro has shipped with. They are part of the stored data: a renamed
 * alias makes every sealed token unreadable (users signed out) and resets the app-lock key. Never change them.
 */
object KeystoreAliases {
    /** [KeystoreSecretBox]: AES-256-GCM, no user authentication. */
    const val SEALED_STORE = "yumeiro_secrets_v1"

    /** [UserAuthKey]: AES-GCM, usable only right after a strong biometric or the device credential. */
    const val LOCK = "yumeiro_lock_v1"

    internal const val KEYSTORE = "AndroidKeyStore"
}
