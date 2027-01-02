/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.di

import android.app.Application
import android.content.Context
import android.content.Intent
import dev.asfakul.yumeiro.MainActivity
import dev.asfakul.yumeiro.continuewatching.ContinueSource
import dev.asfakul.yumeiro.event.EventBus
import dev.asfakul.yumeiro.online.OnlineContinueSource
import dev.asfakul.yumeiro.security.Privacy
import dev.asfakul.yumeiro.profiles.ProfilesLockState
import dev.asfakul.yumeiro.security.core.PrivacyState
import dev.asfakul.yumeiro.security.core.ProfileLockState
import dev.asfakul.yumeiro.widget.WidgetHost
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Restructure Phase 1 (rebuild ADR-0001): the app's dependency graph (Koin). Each feature adds its own module when it
 * moves out of `:app` (Phase 2, strangler order). Kept only while the measured release APK cost stays within the 1 % cap
 * (rebuild ADR-0011).
 */
object AppGraph {
    /**
     * P2-11b: the app's one event bus (ADR-0001). A plain value, not only a binding, so code that runs before [start]
     * (the pending-restore step in MTApplication.onCreate) can publish; the graph binds this same instance.
     */
    val events: EventBus = EventBus()

    /** Features add their Koin modules here as they migrate. */
    internal val modules: List<Module> = listOf(
        module {
            single { events }
            // P2-11b: the contracts the Continue Watching widget reads.
            single<ContinueSource> { OnlineContinueSource(androidContext()) }
            single<PrivacyState> { Privacy }
            single<ProfileLockState> { ProfilesLockState(androidContext()) }
            single<WidgetHost> { ShellWidgetHost }
        },
    )

    @Volatile private var startedFor: Application? = null

    /**
     * Called once from [dev.asfakul.yumeiro.MTApplication.onCreate], main process only. A second call for the same
     * Application does nothing. A call for a new Application (only in Robolectric, which makes one per test) restarts the
     * graph: before, the graph kept the first test's context.
     */
    @Synchronized
    fun start(app: Application) {
        if (startedFor === app && GlobalContext.getOrNull() != null) return
        if (GlobalContext.getOrNull() != null) stopKoin()
        startKoin {
            androidContext(app)
            modules(modules)
        }
        startedFor = app
    }
}

/** The shell's answer to the widget: a tap opens the main screen. */
internal object ShellWidgetHost : WidgetHost {
    override fun mainIntent(context: Context): Intent = Intent(context, MainActivity::class.java)
}
