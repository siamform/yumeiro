/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.di

import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Restructure Phase 1 (rebuild ADR-0001): the app's dependency graph (Koin). It starts empty; each feature adds its
 * own module when it moves out of `:app` (Phase 2, strangler order). Kept only while the measured release APK cost
 * stays within the 1 % cap (rebuild ADR-0011).
 */
object AppGraph {
    /** Features add their Koin modules here as they migrate. */
    internal val modules: List<Module> = listOf(module { })

    /** Called once from [dev.asfakul.yumeiro.MTApplication.onCreate], main process only. */
    fun start(app: Application) {
        if (GlobalContext.getOrNull() != null) return
        startKoin {
            androidContext(app)
            modules(modules)
        }
    }
}
