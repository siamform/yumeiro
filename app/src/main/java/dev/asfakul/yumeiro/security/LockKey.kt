/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security

import android.os.Build
import androidx.annotation.RequiresApi
import dev.asfakul.yumeiro.security.core.UserAuthKey
import javax.crypto.Cipher

/**
 * App-lock key: AES-GCM in the Android Keystore that can only be used for a few seconds after a
 * strong biometric or the device PIN/pattern. The app lock opens only when this key encrypts a
 * challenge, so the unlock is tied to real user authentication (not just a callback).
 *
 * Restructure P1-7: the Keystore code lives in `:core-android-security` ([UserAuthKey], alias `yumeiro_lock_v1`,
 * unchanged). This object keeps `@RequiresApi(R)` so lint still checks the version at the call site (`Privacy`).
 */
@RequiresApi(Build.VERSION_CODES.R)
internal object LockKey {
    private val key = UserAuthKey()

    /** A cipher ready for the prompt, or null when the device can't provide one (falls back). */
    fun cipher(): Cipher? = key.cipher()

    /** True when the authenticated cipher can actually encrypt (i.e. the user really authenticated). */
    fun verify(cipher: Cipher): Boolean = key.verify(cipher)
}
