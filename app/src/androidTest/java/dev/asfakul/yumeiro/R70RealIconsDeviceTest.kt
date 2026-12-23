/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.ui.screens.online.ChannelAvatar
import dev.asfakul.yumeiro.ui.screens.online.ExtensionLogo
import dev.asfakul.yumeiro.ui.screens.online.ExtensionShelf
import dev.asfakul.yumeiro.ui.screens.online.ShelfIcon
import dev.asfakul.yumeiro.ui.screens.sites.TelegramAvatar
import dev.asfakul.yumeiro.ui.theme.MTPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 22-Dec item 6 (owner, 2026-12-23) "use real icon not the text/first letter as icon", on a phone / TV emulator.
 * A source, extension, channel or Telegram avatar with no picture of its own now draws a real glyph (like Mihon's
 * default-source icon and CloudStream's extension icon), never its first letters. Fail-before: the old code
 * draws "Q", "QZ" and "M" and there is no glyph. Log tag R70_ICONS, RESULT_ICONS PASS.
 */
@RunWith(AndroidJUnit4::class)
class R70RealIconsDeviceTest {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun log(s: String) = Log.i("R70_ICONS", s)

    @Before fun setUp() {
        dev.asfakul.yumeiro.online.OnlineRuntime.init(ctx)
        dev.asfakul.yumeiro.cache.DataCache.init(ctx)
    }

    @Test fun logoLessThingsShowAGlyphNotALetter() {
        rule.setContent {
            MTPlayerTheme {
                Column {
                    ExtensionLogo("Qyu R70 No Logo")
                    ChannelAvatar("QZ r70 hue", selected = false)
                    ShelfIcon(ExtensionShelf.Row("r70", "R70 Shelf", "1", ExtensionShelf.Provider.MANGAYOMI, ExtensionShelf.Media.MANGA))
                    TelegramAvatar(null, "movies_r70")
                }
            }
        }
        rule.waitForIdle()
        val glyphs = rule.onAllNodesWithTag("logo_glyph", useUnmergedTree = true).fetchSemanticsNodes().size
        val extGlyph = rule.onAllNodesWithTag("ext_logo_glyph", useUnmergedTree = true).fetchSemanticsNodes().size
        val letters = listOf("Q", "QZ", "MY", "M").sumOf { rule.onAllNodesWithText(it, useUnmergedTree = true).fetchSemanticsNodes().size }
        log("glyphs=$glyphs extGlyph=$extGlyph letters=$letters")
        assertEquals("no letters drawn as icons", 0, letters)
        assertEquals("source logo shows its glyph", 1, extGlyph)
        assertTrue("channel, shelf and Telegram glyphs: $glyphs", glyphs >= 3)
        log("RESULT_ICONS PASS")
    }
}
