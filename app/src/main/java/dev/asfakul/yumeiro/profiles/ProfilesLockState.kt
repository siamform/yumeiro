/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.profiles

import android.content.Context
import dev.asfakul.yumeiro.security.core.ProfileLockState

/** Restructure P2-11b: the profile-lock contract over [Profiles] (PR-1: a locked profile hides from the widget). */
class ProfilesLockState(context: Context) : ProfileLockState {
    private val app = context.applicationContext
    override fun currentProfileLocked(): Boolean = Profiles.hideFromWidget(app)
}
