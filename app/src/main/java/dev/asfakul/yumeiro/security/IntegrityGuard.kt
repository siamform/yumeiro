/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security

import android.content.Context
import android.content.pm.PackageManager
import dev.asfakul.yumeiro.BuildConfig
import dev.asfakul.yumeiro.security.core.SigningCheck

/**
 * Detects re-signed / repackaged copies of the app.
 *
 * Official releases are signed with one key whose certificate digest is baked into the build.
 * If the running APK is signed by anything else it is an unofficial build: the in-app updater is
 * disabled (official updates could not be installed over it anyway) and Settings shows a notice
 * pointing users to the real download page. Debug builds are never flagged.
 * Restructure P2-6: the rules (unmasking, verdict) are [SigningCheck] in `:core-android-security`; this object keeps the
 * build facts (BuildConfig), reading the signer digests and the cache.
 */
object IntegrityGuard {

    enum class Status { OFFICIAL, DEVELOPMENT, UNOFFICIAL }

    @Volatile private var cached: Status? = null

    fun status(context: Context): Status = cached ?: compute(context.applicationContext).also { cached = it }

    fun isUnofficial(context: Context): Boolean = status(context) == Status.UNOFFICIAL

    private fun compute(context: Context): Status {
        val want = SigningCheck.expectedDigest(BuildConfig.INTEGRITY_BYTES, BuildConfig.UPDATER_TOKEN_KEY)
        return when (SigningCheck.status(BuildConfig.DEBUG, want) { signerDigests(context) }) {
            SigningCheck.Status.OFFICIAL -> Status.OFFICIAL
            SigningCheck.Status.DEVELOPMENT -> Status.DEVELOPMENT
            SigningCheck.Status.UNOFFICIAL -> Status.UNOFFICIAL
        }
    }

    private fun signerDigests(context: Context): List<String> =
        dev.asfakul.yumeiro.OsCompat.signerDigests(context.packageManager.getPackageInfo(context.packageName, dev.asfakul.yumeiro.OsCompat.SIGNING_FLAGS))
}
