/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.widget

import android.content.Context
import android.content.Intent
import dev.asfakul.yumeiro.continuewatching.ContinueSource
import dev.asfakul.yumeiro.diagnostics.DiagLog
import dev.asfakul.yumeiro.security.core.PrivacyState
import dev.asfakul.yumeiro.security.core.ProfileLockState
import org.koin.core.context.GlobalContext

/** P2-11b: what the widget needs from the app shell that no core owns: the screen a tap opens. */
fun interface WidgetHost {
    /** An explicit intent for the app's main screen (no action, no flags; the widget adds them). */
    fun mainIntent(context: Context): Intent
}

/**
 * Restructure P2-11b: the widget's contracts, from the app's DI graph (the system creates the widget, so nothing can be
 * passed in). [current] resolves them at every render, so a restarted graph (a new Application in tests) is used.
 */
internal class WidgetDeps(
    val source: ContinueSource,
    val privacy: PrivacyState,
    val profileLock: ProfileLockState,
    val host: WidgetHost,
) {
    companion object {
        /** Null (logged) when the graph is not started or lacks a binding: a wiring bug, never a normal state. */
        fun current(): WidgetDeps? = runCatching {
            val k = GlobalContext.get()
            WidgetDeps(k.get(), k.get(), k.get(), k.get())
        }.onFailure { DiagLog.error("widget: dependencies", it) }.getOrNull()
    }
}
