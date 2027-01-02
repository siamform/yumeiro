/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.motion

/**
 * Restructure P2-22a (rebuild features/ui.md P2-22): what motion needs from the app, set once by
 * `MTApplication.onCreate` next to `ThemeHooks`. With these [FluidMotion] and [PerfMode] no longer name `:app` code, so
 * they can move to `:core-android-design-system` (P2-22b).
 *
 * Unset (a test without the app): the device is cool and the build is a release one (Perf mode stays off).
 */
object MotionHooks {
    /** True while heat or battery saver holds the app back (`HeatGuard.level` is not COOL): the window caps at 60 Hz. */
    @Volatile var isHot: () -> Boolean = { false }

    /**
     * True in debug builds (`BuildConfig.DEBUG`): only they can turn on [PerfMode]. P2-23d-2: also gates
     * `ScrollMemory`'s logcat trace (the device tests read it).
     */
    @Volatile var isDebugBuild: () -> Boolean = { false }
}
