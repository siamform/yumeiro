/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.settings

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.network.ModernTls
import dev.asfakul.yumeiro.network.YuWireGuard
import dev.asfakul.yumeiro.ui.theme.SpotifyGreen
import dev.asfakul.yumeiro.ui.theme.TextPrimary
import dev.asfakul.yumeiro.ui.theme.TextSecondary
import dev.asfakul.yumeiro.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Product name and the config's shape (not translated). */
private const val WIREGUARD = "WireGuard"
private const val CONF_SAMPLE = "[Interface]\nPrivateKey = …\nAddress = …\n\n[Peer]\nPublicKey = …\nEndpoint = …\nAllowedIPs = 0.0.0.0/0"

/** r58 item 33: Settings → Network → Modern TLS (Conscrypt). Existing toggle row; applies from the next start. */
@Composable
fun ModernTlsCard() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(ModernTls.installed) }
    var restart by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        on = withContext(Dispatchers.IO) { ModernTls.enabled(context) }
        restart = on != ModernTls.installed
    }
    SettingsCard {
        SettingsToggleRow(
            title = tr(R.string.modern_tls_engine, "Modern TLS engine"),
            subtitle = tr(R.string.modern_tls_engine_sub, "Uses Conscrypt, so sites that need TLS 1.3 open on older Android. On by default on Android 9 and older. Web pages are not affected"),
            checked = on,
            onCheckedChange = { v ->
                on = v; restart = v != ModernTls.installed
                ModernTls.setEnabled(context, v)
            },
            testTag = "toggle_modern_tls",
        )
        Text(
            if (restart) tr(R.string.applies_after_you_restart_yumeiro, "Applies after you restart Yumeiro.")
            else if (ModernTls.installed) tr(R.string.in_use_conscrypt, "In use: Conscrypt.") else tr(R.string.in_use_androids_own_tls, "In use: Android's own TLS."),
            color = TextTertiary, fontSize = 11.sp, modifier = Modifier.testTag("modern_tls_state"),
        )
    }
}

/**
 * r58 item 33: Settings → Network → WireGuard. The user's own WireGuard config, for Yumeiro's traffic only.
 * Existing settings styles (card, text field, toggle row, text buttons); Yumeiro ships no servers.
 */
@Composable
fun WireGuardSettingsCard() {
    val context = LocalContext.current
    val status by YuWireGuard.status.collectAsState()
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf<YuWireGuard.Summary?>(null) }
    var wantOn by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var handshake by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { summary = YuWireGuard.savedSummary(context); wantOn = YuWireGuard.isOn(context) }
        loaded = true
    }
    LaunchedEffect(status.phase) {
        while (status.phase == YuWireGuard.Phase.ON) { handshake = YuWireGuard.lastHandshakeAgoMs(); delay(2_000) }
        handshake = null
    }
    fun connectNow() {
        busy = true; result = null
        scope.launch {
            val err = withContext(Dispatchers.IO) { YuWireGuard.connect(context) }
            if (err != null) { wantOn = false; result = tr(R.string.failed, "Failed · %1\$s", err) }
            busy = false
        }
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) connectNow()
        else { wantOn = false; result = tr(R.string.android_didnt_allow_the_vpn, "Android didn't allow the VPN, so it stays off.") }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().take(64 * 1024).toByteArray().decodeToString() } }.getOrNull().orEmpty()
            }
            editing = true; result = null
        }
    }

    SettingsCard {
        Text(WIREGUARD, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Text(
            tr(R.string.wireguard_card_sub, "Send only Yumeiro's traffic through your own WireGuard server or a VPN you chose. Paste or import its .conf file. Yumeiro ships no servers."),
            color = TextSecondary, style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        val s = summary
        if (s == null || editing) {
            OutlinedTextField(
                text, { text = it; result = null }, minLines = 4, maxLines = 8,
                label = { Text(tr(R.string.wireguard_config, "WireGuard config")) },
                placeholder = { Text(CONF_SAMPLE, color = TextTertiary, fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth().testTag("wg_config"),
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { runCatching { picker.launch(arrayOf("*/*")) } }, modifier = Modifier.testTag("wg_import")) {
                    Text(tr(R.string.wg_import_file, "Import file"), color = SpotifyGreen, fontWeight = FontWeight.SemiBold)
                }
                if (s != null) TextButton(onClick = { editing = false; text = ""; result = null }, modifier = Modifier.testTag("wg_cancel")) {
                    Text(tr(R.string.cancel, "Cancel"), color = SpotifyGreen, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    enabled = loaded && !busy && text.isNotBlank(),
                    onClick = {
                        val t = text
                        scope.launch {
                            val err = withContext(Dispatchers.IO) { YuWireGuard.save(context, t) }
                            if (err != null) result = tr(R.string.failed, "Failed · %1\$s", err)
                            else { summary = withContext(Dispatchers.IO) { YuWireGuard.savedSummary(context) }; editing = false; text = ""; result = tr(R.string.wg_config_saved, "Config saved.") }
                        }
                    },
                    modifier = Modifier.testTag("wg_save"),
                ) { Text(tr(R.string.save, "Save"), color = SpotifyGreen, fontWeight = FontWeight.SemiBold) }
            }
        } else {
            Text(
                tr(R.string.wireguard_server_summary, "Server %1\$s · address %2\$s", s.endpoint, s.addresses),
                color = TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("wg_summary"),
            )
            SettingsDivider()
            SettingsToggleRow(
                title = tr(R.string.use_wireguard, "Use WireGuard"),
                subtitle = if (s.fullRoute) tr(R.string.wireguard_full_route_sub, "All of Yumeiro's traffic uses the tunnel; home network devices (casting, servers) may be out of reach")
                else tr(R.string.wireguard_split_route_sub, "Only the config's AllowedIPs use the tunnel"),
                checked = wantOn || status.phase == YuWireGuard.Phase.ON,
                enabled = !busy,
                onCheckedChange = { v ->
                    result = null
                    if (v) {
                        wantOn = true
                        val ask = YuWireGuard.consentIntent(context)
                        if (ask == null) connectNow()
                        else runCatching { consent.launch(ask) }.onFailure {
                            wantOn = false
                            result = tr(R.string.this_device_cant_show_vpn_permission, "This device can't show Android's VPN permission screen, so WireGuard can't start here.")
                        }
                    } else {
                        wantOn = false
                        scope.launch { withContext(Dispatchers.IO) { YuWireGuard.disconnect(context) } }
                    }
                },
                testTag = "toggle_wireguard",
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(enabled = !busy, onClick = { editing = true; result = null }, modifier = Modifier.testTag("wg_replace")) {
                    Text(tr(R.string.wg_replace, "Replace"), color = SpotifyGreen, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    enabled = !busy,
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { YuWireGuard.remove(context) }
                            summary = null; wantOn = false; result = tr(R.string.wg_config_removed, "Config removed.")
                        }
                    },
                    modifier = Modifier.testTag("wg_remove"),
                ) { Text(tr(R.string.wg_remove, "Remove"), color = SpotifyGreen, fontWeight = FontWeight.SemiBold) }
            }
        }
        SettingsDivider()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            if (busy || status.phase == YuWireGuard.Phase.CONNECTING) {
                CircularProgressIndicator(color = SpotifyGreen, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(8.dp))
            }
            val hs = handshake
            Text(
                result ?: when (status.phase) {
                    YuWireGuard.Phase.ON -> if (hs != null) tr(R.string.wireguard_on_handshake, "On · last handshake %1\$s s ago", (hs / 1000).toString())
                        else tr(R.string.wireguard_on_no_handshake, "On · no handshake yet. Check the server address and keys.")
                    YuWireGuard.Phase.CONNECTING -> tr(R.string.connecting, "Connecting…")
                    YuWireGuard.Phase.FAILED -> tr(R.string.failed, "Failed · %1\$s", status.detail)
                    YuWireGuard.Phase.OFF -> tr(R.string.not_in_use, "Not in use.")
                },
                color = if (status.phase == YuWireGuard.Phase.FAILED && result == null || result?.startsWith("Failed") == true) MaterialTheme.colorScheme.error else TextSecondary,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).testTag("wg_status"),
            )
        }
        Text(
            tr(R.string.wireguard_footnote, "Android allows one VPN at a time: this turns off another VPN app. Your WireGuard server sees which sites Yumeiro opens."),
            color = TextTertiary, fontSize = 11.sp,
        )
    }
}
