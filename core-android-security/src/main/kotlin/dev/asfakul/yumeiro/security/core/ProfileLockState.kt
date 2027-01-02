/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

/**
 * Restructure P2-11b: whether the open profile is locked (a PIN or the biometric lock), read-only. The app's
 * `profiles.Profiles` implements it; surfaces outside the app (the widget, PR-1) show nothing of a locked profile.
 */
fun interface ProfileLockState {
    /** True while the open profile has a PIN or the biometric lock. May read a file: call it off the main thread. */
    fun currentProfileLocked(): Boolean
}
