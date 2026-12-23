/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.youtube.music.SongCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 22-Dec item 17: Settings › Music & sound › Offline cache. "Cache played songs for offline" (default on), the
 * cache's total size and song count, and clearing it. Per-song removal is on each song's menu.
 */
@Composable
internal fun SongCacheCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(SongCache.isEnabled(context)) }
    val tick by SongCache.changed.collectAsState()
    val stats by produceState(0L to 0, tick) {
        value = withContext(Dispatchers.IO) {
            runCatching { SongCache.sizeBytes(context) to SongCache.cachedIds(context).size }.getOrDefault(0L to 0)
        }
    }
    SettingsCard {
        SettingsToggleRow(
            tr(R.string.ym_cache_toggle, "Cache played songs for offline"),
            tr(R.string.ym_cache_toggle_sub, "Songs you play are kept for 15 days after the last play and then play with no connection. Off: songs stream, only downloads stay."),
            on, { on = it; SongCache.setEnabled(context, it) }, "setting_ym_song_cache",
        )
        SettingsDivider()
        SettingsActionRow(
            tr(R.string.ym_cache_clear, "Clear cached songs"),
            tr(R.string.ym_cache_size, "%1\$d songs · %2\$s", stats.second, SongCache.label(stats.first)),
            "setting_ym_song_cache_clear", danger = true,
        ) {
            scope.launch(Dispatchers.IO) { runCatching { SongCache.clear(context) } }
        }
    }
}
