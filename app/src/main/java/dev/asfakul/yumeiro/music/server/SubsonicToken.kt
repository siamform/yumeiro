/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.music.server

import java.security.MessageDigest

/**
 * The Subsonic API's token login (API 1.13+): `t = md5(password + salt)`, sent with a fresh random salt `s` on every
 * request. MD5 is fixed by the protocol (every Navidrome / Airsonic / Subsonic server checks exactly this), so it
 * cannot be swapped for a stronger hash. It signs requests only; nothing of Yumeiro's is stored or protected with it
 * (the password itself is sealed with the Android Keystore, see SecretBox).
 */
internal object SubsonicToken {
    fun of(password: String, salt: String): String =
        MessageDigest.getInstance("MD5").digest((password + salt).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
