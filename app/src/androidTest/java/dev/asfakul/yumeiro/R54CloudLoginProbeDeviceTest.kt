/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.telegram.td.TgAccounts
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/** r54 probe: can a device test sign in on Telegram's test DC at all (TG_TEST_PHONE or a random 99966 number)? */
@RunWith(AndroidJUnit4::class)
class R54CloudLoginProbeDeviceTest {
    @Test fun signsInOnTestDc(): Unit = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val kind = TgTestLogin.signIn(ctx)
        android.util.Log.i("YuCloudLogin", "signed in with $kind")
        TgAccounts.closeAll()
    }
}
