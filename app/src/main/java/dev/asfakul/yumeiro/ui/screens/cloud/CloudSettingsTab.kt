/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.cloud

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.cloud.CloudCrypt
import dev.asfakul.yumeiro.cloud.CloudPlay
import dev.asfakul.yumeiro.cloud.CloudSettings
import dev.asfakul.yumeiro.cloud.CloudTd
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.online.telegram.td.TgAccounts
import dev.asfakul.yumeiro.ui.components.AppMessages
import dev.asfakul.yumeiro.ui.screens.downloads.CloudPick
import dev.asfakul.yumeiro.ui.screens.settings.GlassGroup
import dev.asfakul.yumeiro.ui.screens.settings.GroupLabel
import dev.asfakul.yumeiro.ui.screens.settings.IconTile
import dev.asfakul.yumeiro.ui.screens.settings.StatusChip
import dev.asfakul.yumeiro.ui.theme.LocalMtPalette
import dev.asfakul.yumeiro.ui.theme.yuRound
import kotlinx.coroutines.launch

/** r53 item 27 (3, 4, 5, 7, 11): account, where files go, their names, how many parts upload at once, encryption. */
@Composable
internal fun CloudSettingsTab(onOpenTelegram: () -> Unit) {
    val context = LocalContext.current
    val p = LocalMtPalette.current
    val s by CloudSettings.state.collectAsState()
    val tick by dev.asfakul.yumeiro.online.telegram.td.TgAccountSlots.changes.collectAsState()
    val signedIn = remember(tick) { TgAccounts.signedInHint(context) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp).testTag("cloud_settings"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassGroup {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Default.Cloud, p.accent, size = 42)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr(R.string.cloud_account, "Telegram account"), color = p.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(if (signedIn) tr(R.string.cloud_account_on, "Connected: uploads use your account") else tr(R.string.cloud_account_off, "Not connected"), color = p.textTertiary, fontSize = 12.sp)
                }
                if (signedIn) StatusChip(tr(R.string.on, "On"), true)
                else TextButton(onClick = onOpenTelegram, modifier = Modifier.testTag("cloud_connect")) { Text(tr(R.string.connect, "Connect")) }
            }
        }
        // r53: the same accounts as the Telegram tab; the default one holds new uploads.
        if (signedIn) GlassGroup { Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) { dev.asfakul.yumeiro.ui.screens.sites.TelegramAccountsList(onSwitched = {}, onAdd = onOpenTelegram) } }
        DestinationGroup(s, signedIn)
        GroupLabel(tr(R.string.cloud_template, "File name template"))
        GlassGroup {
            Column(Modifier.padding(14.dp)) {
                var t by remember { mutableStateOf(s.template) }
                OutlinedTextField(t, { t = it; CloudSettings.setTemplate(it) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("cloud_template"))
                Text(tr(R.string.cloud_template_help, "Tokens: {Title} {Season} {Episode} {Quality} {Source} {ext}. Empty parts are left out."), color = p.textTertiary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        GroupLabel(tr(R.string.cloud_chunks, "Parallel chunks"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CloudSettings.CHUNK_CHOICES.forEach { n ->
                FilterChip(selected = s.chunks == n, onClick = { CloudSettings.setChunks(n) }, label = { Text(n.toString()) }, modifier = Modifier.testTag("cloud_chunks_$n"))
            }
        }
        if (CloudCrypt.available()) EncryptionGroup(s)
    }
}

@Composable
private fun DestinationGroup(s: CloudSettings.State, signedIn: Boolean) {
    val context = LocalContext.current
    val p = LocalMtPalette.current
    val scope = rememberCoroutineScope()
    var channels by remember { mutableStateOf<List<CloudTd.Channel>?>(null) }
    GroupLabel(tr(R.string.cloud_destination, "Default destination"))
    GlassGroup {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            val active = dev.asfakul.yumeiro.online.telegram.td.TgAccountSlots.active(context)
            val dest = CloudSettings.destinationFor(s, active)
            Choice(dest == CloudSettings.SAVED, tr(R.string.saved_messages, "Saved Messages"), "cloud_dest_saved") { CloudSettings.setDestination(CloudSettings.SAVED, "") }
            channels?.forEach { c -> Choice(dest == c.chatId, c.title, "cloud_dest_${c.chatId}") { CloudSettings.setDestination(c.chatId, c.title, dev.asfakul.yumeiro.online.telegram.td.TgAccountSlots.active(context)) } }
            if (dest != CloudSettings.SAVED && channels?.none { it.chatId == dest } != false) {
                Choice(true, s.destinationName, "cloud_dest_current") {}
            }
            if (signedIn && channels == null) TextButton(onClick = {
                scope.launch {
                    runCatching { CloudTd(CloudPlay.client(context)).ownChannels() }
                        .onSuccess { channels = it; if (it.isEmpty()) AppMessages.info(context, tr(R.string.cloud_no_channels, "You don't own a channel you can post in")) }
                        .onFailure { AppMessages.error(context, CloudActions.failText(it)) }
                }
            }, modifier = Modifier.testTag("cloud_dest_channels")) { Text(tr(R.string.cloud_pick_channel, "Use one of my channels…"), color = p.accent) }
        }
    }
}

@Composable
private fun EncryptionGroup(s: CloudSettings.State) {
    val context = LocalContext.current
    val p = LocalMtPalette.current
    GroupLabel(tr(R.string.cloud_encryption, "Encryption"))
    GlassGroup {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Choice(s.encrypt == CloudSettings.Encrypt.OFF, tr(R.string.off, "Off"), "cloud_enc_off") { CloudSettings.setEncrypt(CloudSettings.Encrypt.OFF) }
            Choice(s.encrypt == CloudSettings.Encrypt.STANDARD, tr(R.string.cloud_enc_standard, "On, passphrase kept on this phone"), "cloud_enc_standard") { CloudSettings.setEncrypt(CloudSettings.Encrypt.STANDARD) }
            Choice(s.encrypt == CloudSettings.Encrypt.ASK, tr(R.string.cloud_enc_ask, "On, ask for a passphrase every time"), "cloud_enc_ask") { CloudSettings.setEncrypt(CloudSettings.Encrypt.ASK) }
            if (s.encrypt == CloudSettings.Encrypt.STANDARD) {
                var pass by remember { mutableStateOf("") }
                OutlinedTextField(
                    pass, { pass = it }, singleLine = true,
                    label = { Text(if (s.hasPassphrase) tr(R.string.cloud_passphrase_change, "New passphrase (one is set)") else tr(R.string.cloud_passphrase, "Passphrase")) },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).testTag("cloud_passphrase_set"),
                )
                TextButton(
                    enabled = pass.length >= CloudPick.MIN_PASS,
                    onClick = { if (CloudSettings.rememberPassphrase(pass)) { pass = ""; AppMessages.success(context, tr(R.string.cloud_passphrase_saved, "Passphrase saved")) } },
                    modifier = Modifier.testTag("cloud_passphrase_save"),
                ) { Text(tr(R.string.save, "Save")) }
            }
            Text(tr(R.string.cloud_enc_note, "TDENC2 (XChaCha20-Poly1305). Without the passphrase nobody can open the file, not even you."), color = p.textTertiary, fontSize = 12.sp, modifier = Modifier.padding(6.dp))
        }
    }
}

@Composable
private fun Choice(selected: Boolean, label: String, tag: String, onClick: () -> Unit) {
    val p = LocalMtPalette.current
    Row(Modifier.fillMaxWidth().clip(yuRound(12)).clickable(onClick = onClick).padding(vertical = 2.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, color = p.textPrimary, fontSize = 15.sp)
    }
}
