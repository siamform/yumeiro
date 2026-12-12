/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.settings

package dev.asfakul.yumeiro.ui.screens.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.ui.theme.SpotifyGreen
import dev.asfakul.yumeiro.ui.theme.TextTertiary

/**
 * r50 item 12: a length in whole seconds: the usual choices as chips, plus "Custom" for any other length in
 * [min]..[max] (42 s, 85 s, …). A length that is not one of the chips shows as its own selected chip. 0 in
 * [choices] is "Off".
 */
@Composable
internal fun SecondsChoice(value: Int, choices: List<Int>, min: Int, max: Int, tag: String, label: @Composable (Int) -> String, onPick: (Int) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp).testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { sec ->
            FilterChip(
                selected = value == sec && !editing, onClick = { editing = false; onPick(sec) },
                label = { Text(if (sec == 0) tr(R.string.off, "Off") else label(sec)) },
                modifier = Modifier.testTag("${tag}_$sec"),
            )
        }
        if (value !in choices && !editing) FilterChip(selected = true, onClick = { text = value.toString(); editing = true },
            label = { Text(tr(R.string.custom_seconds_value, "Custom: %1\$d s", value)) }, modifier = Modifier.testTag("${tag}_current"))
        FilterChip(selected = editing, onClick = { text = if (value in choices) "" else value.toString(); editing = !editing },
            label = { Text(tr(R.string.custom, "Custom")) }, modifier = Modifier.testTag("${tag}_custom"))
    }
    if (editing) {
        val n = text.trim().toIntOrNull()
        val ok = n != null && n in min..max
        fun apply() { if (ok) { onPick(n!!); editing = false } }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                text, { t -> text = t.filter { it.isDigit() }.take(4) }, singleLine = true,
                label = { Text(tr(R.string.seconds_between, "Seconds (%1\$d–%2\$d)", min, max)) },
                isError = text.isNotEmpty() && !ok,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { apply() }),
                modifier = Modifier.width(200.dp).testTag("${tag}_field"),
            )
            TextButton(onClick = { apply() }, enabled = ok, modifier = Modifier.testTag("${tag}_set")) {
                Text(tr(R.string.set, "Set"), color = if (ok) SpotifyGreen else TextTertiary)
            }
        }
    }
}
