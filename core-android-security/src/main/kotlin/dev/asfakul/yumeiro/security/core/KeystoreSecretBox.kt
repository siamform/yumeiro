/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Restructure P1-7: Keystore sealing moved unchanged from `security.SecretBox` (v2.7.3). An AES-256-GCM key generated
 * inside the Android Keystore under [alias]; the key never leaves the Keystore and is not part of backups, so a restored
 * or migrated device can't open old values and the user signs in again. Format: [SealedEnvelope].
 *
 * One lookup failure is retried once with a fresh key handle (the cached handle can go stale).
 */
class KeystoreSecretBox(private val alias: String = KeystoreAliases.SEALED_STORE) : SecretSealer {
    override fun isSealed(stored: String): Boolean = SealedEnvelope.isSealed(stored)

    override fun seal(plain: String): String? = sealWith(plain) ?: run { cachedKey = null; sealWith(plain) }

    private fun sealWith(plain: String): String? = runCatching {
        SealedEnvelope.seal(key(), plain) { Base64.encodeToString(it, Base64.NO_WRAP) }
    }.getOrNull()

    override fun open(stored: String): String? = openWith(stored) ?: run { cachedKey = null; openWith(stored) }

    private fun openWith(stored: String): String? = runCatching {
        SealedEnvelope.open(key(), stored) { Base64.decode(it, Base64.NO_WRAP) }
    }.getOrNull()

    /** R35: the key handle, kept after the first lookup (loading the Keystore each time cost several binder calls). */
    @Volatile private var cachedKey: SecretKey? = null

    private fun key(): SecretKey = cachedKey ?: synchronized(this) { cachedKey ?: lookUpKey().also { cachedKey = it } }

    private fun lookUpKey(): SecretKey {
        val ks = KeyStore.getInstance(KeystoreAliases.KEYSTORE).apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KeystoreAliases.KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }
}
