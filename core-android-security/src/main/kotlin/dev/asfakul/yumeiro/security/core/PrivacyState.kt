/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

import kotlinx.coroutines.flow.StateFlow

/**
 * Restructure P2-6 (rebuild ADR-0001 L65-66, the security level-2 map): the privacy switches as read-only state.
 * The app's `security.Privacy` implements it and keeps the writes, the prefs file `privacy` and the lock prompt. Features read
 * this interface, not the object, so a feature module never depends on `:app` (the first one is the widget, P2-11).
 */
interface PrivacyState {
    /** While on, players and readers skip writing history and progress. */
    val incognito: StateFlow<Boolean>

    /** The app lock (biometric or device credential) is on. */
    val lockEnabled: StateFlow<Boolean>

    /** Seconds in the background before the lock comes back (0 = every time). */
    val lockAfter: StateFlow<Int>

    /** The pick to hide the app from recent apps and screenshots. It applies (FLAG_SECURE) only while the lock is on. */
    val hideInRecents: StateFlow<Boolean>

    /** True while the lock gate is up. */
    val locked: StateFlow<Boolean>
}
