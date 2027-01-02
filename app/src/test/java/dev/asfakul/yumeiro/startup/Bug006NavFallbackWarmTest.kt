package dev.asfakul.yumeiro.startup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.profiles.Profiles
import dev.asfakul.yumeiro.ui.theme.AccentTone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BUG-006: in another profile whose own bottom bar is unchanged, NavPrefs reads the plain "yu_nav" file. The warm-up
 * loaded only "yu_nav@p<id>", so the plain file was read on the main thread while the bar drew.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Bug006NavFallbackWarmTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @After fun tearDown() { Profiles.resetForTests(ctx) }

    @Test fun anotherProfileWarmsItsOwnAndThePlainNavFile() {
        val p = Profiles.add(ctx, "Second", AccentTone.entries.first())
        Profiles.select(ctx, p.id)
        val names = PrefsWarmup.names(ctx)
        assertTrue("own file not warmed: $names", "yu_nav@p${p.id}" in names)
        assertTrue("plain fallback not warmed: $names", "yu_nav" in names)
        assertEquals("a name is warmed twice: $names", names.size, names.toSet().size)
    }

    @Test fun theMainProfileWarmsTheSameListAsBefore() {
        Profiles.resetForTests(ctx)
        assertEquals(PrefsWarmup.FIRST_FRAME, PrefsWarmup.names(ctx))
    }
}
