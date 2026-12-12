/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.r48

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import dev.asfakul.yumeiro.ui.screens.online.PlayerAction
import dev.asfakul.yumeiro.ui.screens.online.PlayerActions
import org.junit.Assert.assertEquals
import org.junit.Test

/** r48 item 10: full screen shows one Next, not two. */
class FullscreenNextTest {
    private fun a(key: String) = PlayerAction(key, Icons.Default.Download, key, key) {}
    private val all = listOf(a(PlayerActions.EPISODES), a(PlayerActions.NEXT), a(PlayerActions.SOURCES))

    @Test fun rowDropsNextWhileTheCentreNextShows() =
        assertEquals(listOf(PlayerActions.EPISODES, PlayerActions.SOURCES), PlayerActions.rowActions(all, centreNextShown = true).map { it.key })

    // r50 (owner, D52): the row under the seek bar never shows Next in full screen, even with the centre buttons off.
    @Test fun rowNeverShowsNextInFullScreen() =
        assertEquals(listOf(PlayerActions.EPISODES, PlayerActions.SOURCES), PlayerActions.rowActions(all, centreNextShown = false).map { it.key })
}
