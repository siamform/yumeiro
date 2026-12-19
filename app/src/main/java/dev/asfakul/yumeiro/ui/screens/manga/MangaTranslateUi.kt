/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.sources.manga.MangaTlEngineKind
import dev.asfakul.yumeiro.sources.manga.MangaTlOnline
import dev.asfakul.yumeiro.sources.manga.MangaTlOrder
import dev.asfakul.yumeiro.sources.manga.MangaTlPlan
import dev.asfakul.yumeiro.sources.manga.MangaTlStyle
import dev.asfakul.yumeiro.sources.manga.MangaTranslate
import dev.asfakul.yumeiro.ui.theme.OnAccent
import dev.asfakul.yumeiro.ui.theme.SpotifyGreen
import dev.asfakul.yumeiro.ui.theme.TextPrimary
import dev.asfakul.yumeiro.ui.theme.TextSecondary
import dev.asfakul.yumeiro.ui.theme.TextTertiary
import dev.asfakul.yumeiro.ui.theme.yuRound
import kotlinx.coroutines.launch

/** r62 item 10 (4): the style a translated box is drawn with, readable by device tests (preview and page boxes). */
val TlStyleKey = SemanticsPropertyKey<String>("TlStyle")
var SemanticsPropertyReceiver.tlStyle by TlStyleKey

/** r62: Google Fonts through the system's font provider (Play services); missing provider = the system font. */
private val fontProvider by lazy {
    androidx.compose.ui.text.googlefonts.GoogleFont.Provider("com.google.android.gms.fonts", "com.google.android.gms", R.array.yu_gms_font_certs)
}

/** The family for [f]: the phone's own, or a downloadable Google Font (falls back to the system font until loaded). */
fun tlFontFamily(f: MangaTlStyle.Font, weight: MangaTlStyle.Weight): FontFamily = when {
    f.system != null -> when (f.system) {
        "serif" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        else -> runCatching { FontFamily(android.graphics.Typeface.create(f.system, android.graphics.Typeface.NORMAL)) }.getOrDefault(FontFamily.SansSerif)
    }
    f.google != null -> runCatching {
        FontFamily(androidx.compose.ui.text.googlefonts.Font(androidx.compose.ui.text.googlefonts.GoogleFont(f.google), fontProvider, FontWeight(weight.value)))
    }.getOrDefault(FontFamily.Default)
    else -> FontFamily.Default
}

/** The text style of a translated box for [s] (colour kept readable on the fill). */
@Composable
internal fun tlTextStyle(s: MangaTlStyle.Style): TextStyle {
    val family = remember(s.font, s.weight) { tlFontFamily(s.font, s.weight) }
    val color = Color(MangaTlStyle.readable(s).toInt())
    val onArt = s.fillAlpha < 30
    return TextStyle(
        color = color, fontFamily = family, fontWeight = FontWeight(s.weight.value),
        textAlign = when (s.align) { MangaTlStyle.Align.START -> TextAlign.Start; MangaTlStyle.Align.END -> TextAlign.End; else -> TextAlign.Center },
        // Text straight on the art gets an outline-like shadow in the opposite tone, so it stays readable.
        shadow = if (onArt) Shadow(if (MangaTlStyle.luma(MangaTlStyle.readable(s)) > 0.5f) Color.Black else Color.White, blurRadius = 4f) else null,
    )
}

/** One translated box: fill, text fitted inside (auto size between the style's limits). */
@Composable
internal fun TlBubbleText(text: String, s: MangaTlStyle.Style, modifier: Modifier) {
    val (min, max) = MangaTlStyle.sizeRange(s)
    val fill = Color(s.fill.toInt()).copy(alpha = s.fillAlpha / 100f)
    Box(modifier.background(fill, yuRound(6)).semantics { tlStyle = s.describe() }, contentAlignment = Alignment.Center) {
        BasicText(text, Modifier.padding(2.dp).fillMaxWidth(), style = tlTextStyle(s),
            autoSize = TextAutoSize.StepBased(minFontSize = min.sp, maxFontSize = max.coerceAtLeast(min + 1).sp, stepSize = 0.5.sp))
    }
}

/**
 * F-11 / r62: translated bubbles drawn over one page, placed with the same scaling as the page image, in the
 * person's style. Box numbers (test tags) follow reading order. Long-press hides one box.
 */
@Composable
internal fun TlOverlay(bubbles: List<MangaTlPlan.Bubble>, pageIndex: Int, w: Int, h: Int, fillWidth: Boolean, style: MangaTlStyle.Style, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val (k, dx, dy) = MangaTlPlan.fit(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), w, h, fillWidth)
        val density = LocalDensity.current
        var hidden by remember(bubbles) { mutableStateOf(emptySet<Int>()) }
        bubbles.forEachIndexed { i, b ->
            if (i in hidden) return@forEachIndexed
            val (l, t, r, bt) = MangaTlPlan.layout(b, w).toList()
            TlBubbleText(b.text, style,
                Modifier.offset { IntOffset((dx + l * k).toInt(), (dy + t * k).toInt()) }
                    .size(with(density) { ((r - l) * k).toDp() }, with(density) { ((bt - t) * k).toDp() })
                    .pointerInput(b) { detectTapGestures(onLongPress = { hidden = hidden + i }) }
                    .semantics { contentDescription = b.text }
                    .testTag("tl_box_${pageIndex}_$i"))
        }
    }
}

@Composable
private fun TlChip(label: String, on: Boolean, tag: String, click: () -> Unit) {
    Text(label, color = if (on) OnAccent else TextPrimary, fontSize = 13.sp,
        modifier = Modifier.padding(end = 6.dp, bottom = 6.dp).background(if (on) SpotifyGreen else Color.White.copy(alpha = 0.08f), yuRound(16))
            .clickable(onClick = click).padding(horizontal = 12.dp, vertical = 7.dp).testTag(tag)
            .semantics { selected = on })
}

@Composable
private fun TlLabel(text: String) = Text(text, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))

@Composable
private fun TlNote(text: String, tag: String? = null) =
    Text(text, color = TextTertiary, fontSize = 12.sp, modifier = if (tag != null) Modifier.testTag(tag) else Modifier)

internal fun engineLabel(e: MangaTlEngineKind): String = when (e) {
    MangaTlEngineKind.MLKIT -> tr(R.string.mtl_engine_mlkit, "On this phone (offline)")
    MangaTlEngineKind.GOOGLE -> tr(R.string.mtl_engine_google, "Google Translate (online)")
    MangaTlEngineKind.GEMINI -> tr(R.string.mtl_engine_gemini, "Gemini (your free key)")
    MangaTlEngineKind.GROQ -> tr(R.string.mtl_engine_groq, "Groq (your free key)")
    MangaTlEngineKind.AI -> tr(R.string.yumeiro_ai, "Yumeiro AI")
}

private fun engineNote(e: MangaTlEngineKind): String = when (e) {
    MangaTlEngineKind.MLKIT -> tr(R.string.mtl_note_mlkit, "Read and translated on the phone. Needs a language pack of about 30 MB per language.")
    else -> tr(R.string.mtl_note_online, "Text is read on the phone; only the found sentences are sent to the engine.")
}

/**
 * F-11 / r62 item 10: the reader's Translate pages settings: on/off, engine, languages, OCR quality and reading order,
 * text style (with preview), retranslate, show original, and the offline models on the phone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TranslateSheet(
    s: MangaTranslate.Settings, sourceLang: String?, style: MangaTlStyle.Style, showOriginal: Boolean,
    onChange: (MangaTranslate.Settings) -> Unit, onStyle: (MangaTlStyle.Style) -> Unit, onShowOriginal: (Boolean) -> Unit,
    onRetranslatePage: () -> Unit, onRetranslateChapter: () -> Unit, onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var packs by remember { mutableStateOf<List<String>?>(null) }
    var packsTry by remember { mutableIntStateOf(0) }
    var packNote by remember { mutableStateOf<String?>(null) }
    var styleOpen by remember { mutableStateOf(false) }
    var keyTry by remember { mutableIntStateOf(0) }
    LaunchedEffect(packsTry) { packs = MangaTranslate.packs(context) }
    dev.asfakul.yumeiro.ui.components.TsukiDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("tl_done")) { Text(tr(R.string.done, "Done")) } },
        title = { Text(tr(R.string.translate_pages, "Translate pages")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("tl_sheet")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(R.string.translate_speech_bubbles, "Translate speech bubbles"), Modifier.weight(1f), color = TextPrimary)
                    Switch(s.on, { onChange(s.copy(on = it)) }, modifier = Modifier.testTag("tl_switch"))
                }
                if (s.on) Row(Modifier.clickable { onShowOriginal(!showOriginal) }, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(R.string.mtl_show_original, "Show the original page"), Modifier.weight(1f), color = TextPrimary, fontSize = 13.sp)
                    Switch(showOriginal, onShowOriginal, modifier = Modifier.testTag("tl_original"))
                }
                // r62 item 10 (2): who translates.
                TlLabel(tr(R.string.mtl_engine, "Translated by"))
                FlowRow { for (e in MangaTlEngineKind.entries) TlChip(engineLabel(e), s.engine == e, "tl_engine_${e.code}") { onChange(s.copy(engine = e)) } }
                TlNote(engineNote(s.engine))
                if (s.engine.needsKey) EngineKeyRow(s.engine, keyTry) { keyTry++ }
                if (s.engine == MangaTlEngineKind.AI && !MangaTlOnline.usable(context, s.engine)) TlNote(tr(R.string.mtl_key_needed, "Add your free key to use this engine."), "tl_ai_missing")
                TlLabel(tr(R.string.from, "From"))
                FlowRow {
                    for ((code, label) in MangaTlPlan.FROM) {
                        val shown = if (code == MangaTlPlan.AUTO) sourceLang?.let { "Auto · ${MangaTlPlan.FROM[it]}" } ?: tr(R.string.auto_from_the_page, "Auto · from the page") else label
                        TlChip(shown, s.from == code, "tl_src_$code") { onChange(s.copy(from = code)) }
                    }
                }
                TlLabel(tr(R.string.to_2, "To"))
                FlowRow { for ((code, label) in MangaTlPlan.TARGETS) TlChip(label, s.dst == code, "tl_dst_$code") { onChange(s.copy(dst = code)) } }
                // r62 item 10 (3): OCR speed / accuracy and reading order.
                TlLabel(tr(R.string.mtl_ocr, "Finding text"))
                FlowRow {
                    TlChip(tr(R.string.mtl_q_fast, "Fast"), s.quality == MangaTranslate.Quality.FAST, "tl_q_fast") { onChange(s.copy(quality = MangaTranslate.Quality.FAST)) }
                    TlChip(tr(R.string.balanced, "Balanced"), s.quality == MangaTranslate.Quality.BALANCED, "tl_q_balanced") { onChange(s.copy(quality = MangaTranslate.Quality.BALANCED)) }
                    TlChip(tr(R.string.mtl_q_accurate, "Accurate (small text)"), s.quality == MangaTranslate.Quality.ACCURATE, "tl_q_accurate") { onChange(s.copy(quality = MangaTranslate.Quality.ACCURATE)) }
                }
                TlLabel(tr(R.string.mtl_order, "Reading order"))
                FlowRow {
                    TlChip(tr(R.string.auto, "Auto"), s.order == MangaTlOrder.Dir.AUTO, "tl_order_auto") { onChange(s.copy(order = MangaTlOrder.Dir.AUTO)) }
                    TlChip(tr(R.string.mtl_order_rtl, "Right to left"), s.order == MangaTlOrder.Dir.RTL, "tl_order_rtl") { onChange(s.copy(order = MangaTlOrder.Dir.RTL)) }
                    TlChip(tr(R.string.mtl_order_ltr, "Left to right"), s.order == MangaTlOrder.Dir.LTR, "tl_order_ltr") { onChange(s.copy(order = MangaTlOrder.Dir.LTR)) }
                    TlChip(tr(R.string.mtl_order_ttb, "Top to bottom"), s.order == MangaTlOrder.Dir.TTB, "tl_order_ttb") { onChange(s.copy(order = MangaTlOrder.Dir.TTB)) }
                }
                // r62 item 10 (4) and (5).
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { styleOpen = true }, modifier = Modifier.testTag("tl_style_open")) { Text(tr(R.string.mtl_text_style, "Text style")) }
                    TextButton(onClick = onRetranslatePage, enabled = s.on, modifier = Modifier.testTag("tl_redo_page")) { Text(tr(R.string.mtl_redo_page, "Retranslate page")) }
                    TextButton(onClick = onRetranslateChapter, enabled = s.on, modifier = Modifier.testTag("tl_redo_chapter")) { Text(tr(R.string.mtl_redo_chapter, "Retranslate chapter")) }
                }
                TlNote(tr(R.string.long_press_a_translation_to_hide, "Long-press a translation to hide it."))
                // r62 item 10 (1, 7): the offline models on this phone.
                TlLabel(tr(R.string.language_packs_on_this_phone, "Language packs on this phone"))
                TlNote(tr(R.string.mtl_models_ocr, "Text reading for Japanese, Chinese, Korean and Latin scripts is built into the app."))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(R.string.download_language_packs_on_wi_fi, "Download language packs on Wi-Fi only"), Modifier.weight(1f), color = TextPrimary, fontSize = 13.sp)
                    Switch(s.wifiOnly, { onChange(s.copy(wifiOnly = it)) }, modifier = Modifier.testTag("tl_wifi"))
                }
                val list = packs
                when {
                    list == null -> TlNote(tr(R.string.checking, "Checking…"))
                    list.isEmpty() -> TlNote(tr(R.string.none_yet_english_is_built_in, "None yet. English is built in; others download the first time you use them."), "tl_packs_none")
                    else -> for (code in list) Row(Modifier.fillMaxWidth().testTag("tl_pack_$code"), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(MangaTlPlan.TARGETS[code] ?: MangaTlPlan.FROM[code] ?: java.util.Locale.forLanguageTag(code).displayLanguage, color = TextPrimary, fontSize = 13.sp)
                            Text("ML Kit · ≈ 30 MB", color = TextTertiary, fontSize = 11.sp)
                        }
                        TextButton(onClick = { scope.launch { MangaTranslate.deletePack(context, code); packsTry++ } }, modifier = Modifier.testTag("tl_pack_delete_$code")) {
                            Text(tr(R.string.remove_2, "Remove"))
                        }
                    }
                }
                val pair = s.from.takeIf { it != MangaTlPlan.AUTO && it != s.dst }
                if (pair != null) TextButton(onClick = {
                    packNote = tr(R.string.checking, "Checking…")
                    scope.launch {
                        val r = MangaTranslate.prepare(context, s.copy(engine = MangaTlEngineKind.MLKIT))
                        packNote = if (r.isSuccess) null else tr(R.string.mtl_pack_failed, "Couldn't download the language pack.")
                        packsTry++
                    }
                }, modifier = Modifier.testTag("tl_pack_get")) {
                    Text(tr(R.string.mtl_pack_get, "Download %1\$s → %2\$s for offline use", MangaTlPlan.FROM[pair] ?: pair, MangaTlPlan.TARGETS[s.dst] ?: s.dst))
                }
                packNote?.let { TlNote(it, "tl_pack_note") }
                TlNote(tr(R.string.mtl_models_more, "Larger offline models (NLLB, Opus-MT) are not included: they need 300 MB to 1.2 GB and too much memory."))
            }
        },
    )
    if (styleOpen) TlStyleDialog(style, s.dst, onApply = { onStyle(it); styleOpen = false }, onDismiss = { styleOpen = false })
}

/** Gemini / Groq: the person's own key (hidden as typed, saved encrypted for this profile; never shown again). */
@Composable
private fun EngineKeyRow(e: MangaTlEngineKind, refresh: Int, onSaved: () -> Unit) {
    val context = LocalContext.current
    val has = remember(e, refresh) { MangaTlOnline.hasKey(context, e) }
    val own = remember(e, refresh) { MangaTlOnline.hasOwnKey(context, e) }
    var typed by remember(e) { mutableStateOf("") }
    Text(
        when { own -> tr(R.string.mtl_key_saved, "Key saved on this phone."); has -> tr(R.string.mtl_key_from_ai, "Uses your Yumeiro AI key."); else -> tr(R.string.mtl_key_needed, "Add your free key to use this engine.") },
        color = if (has) SpotifyGreen else TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp).testTag("tl_key_state"),
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(typed, { typed = it }, Modifier.weight(1f).testTag("tl_key_field"), singleLine = true,
            visualTransformation = PasswordVisualTransformation(), label = { Text(tr(R.string.subdl_api_key_label, "API key")) })
        TextButton(onClick = { MangaTlOnline.setKey(context, e, typed); typed = ""; onSaved() }, enabled = typed.isNotBlank(), modifier = Modifier.testTag("tl_key_save")) {
            Text(tr(R.string.save, "Save"))
        }
        if (own) TextButton(onClick = { MangaTlOnline.setKey(context, e, null); onSaved() }, modifier = Modifier.testTag("tl_key_clear")) { Text(tr(R.string.remove_2, "Remove")) }
    }
}

/** A short line in the target language for the preview (so the font is judged on the script it will draw). */
internal fun previewText(dst: String): String = when (dst) {
    "ar" -> "انتظر! لن أدعك تذهب وحدك."
    "bn" -> "দাঁড়াও! তোমাকে একা যেতে দেব না।"
    "hi" -> "रुको! मैं तुम्हें अकेले नहीं जाने दूँगा।"
    "ru" -> "Подожди! Я не отпущу тебя одного."
    "th" -> "เดี๋ยวก่อน! ฉันจะไม่ปล่อยให้เธอไปคนเดียว"
    "es" -> "¡Espera! No dejaré que vayas solo."
    else -> "Wait! I won't let you go alone."
}

/**
 * r62 item 10 (4): text style with a live preview. Changes show on the sample bubble at once; the pages change only
 * on Apply (Cancel keeps the old style).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TlStyleDialog(start: MangaTlStyle.Style, dst: String, onApply: (MangaTlStyle.Style) -> Unit, onDismiss: () -> Unit) {
    var st by remember { mutableStateOf(start) }
    dev.asfakul.yumeiro.ui.components.TsukiDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onApply(st) }, modifier = Modifier.testTag("tl_style_apply")) { Text(tr(R.string.sfx_apply, "Apply")) } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("tl_style_cancel")) { Text(tr(R.string.cancel, "Cancel")) } },
        title = { Text(tr(R.string.mtl_text_style, "Text style")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("tl_style_sheet")) {
                // The preview: a grey "page" with one bubble, drawn exactly as the reader draws a translation.
                Box(Modifier.fillMaxWidth().height(120.dp).background(Color(0xFF8A8A8A), yuRound(8)).padding(16.dp), contentAlignment = Alignment.Center) {
                    TlBubbleText(previewText(dst), st, Modifier.size(220.dp, 80.dp).border(1.dp, Color.Black.copy(alpha = 0.4f), yuRound(6)).testTag("tl_preview"))
                }
                TlLabel(tr(R.string.novel_font, "Font"))
                FlowRow { for (f in MangaTlStyle.fontsFor(dst)) TlChip(f.label, st.font == f, "tl_font_${f.key}") { st = st.copy(font = f) } }
                TlLabel(tr(R.string.size, "Size"))
                FlowRow { for (n in MangaTlStyle.SIZE_CHOICES) TlChip(if (n == 0) tr(R.string.mtl_size_fit, "Fit bubble") else "$n", st.sizeSp == n, "tl_size_$n") { st = st.copy(sizeSp = n) } }
                if (st.sizeSp == 0) {
                    Text("≤ ${st.maxSp} sp", color = TextPrimary, fontSize = 13.sp)
                    Slider(st.maxSp.toFloat(), { st = st.copy(maxSp = it.toInt().coerceIn(10, 32)) }, valueRange = 10f..32f, modifier = Modifier.testTag("tl_size_max"))
                }
                TlLabel(tr(R.string.mtl_weight, "Weight"))
                FlowRow {
                    for (w in MangaTlStyle.Weight.entries) TlChip(when (w) {
                        MangaTlStyle.Weight.NORMAL -> tr(R.string.mtl_w_normal, "Regular"); MangaTlStyle.Weight.MEDIUM -> tr(R.string.r41_medium, "Medium")
                        MangaTlStyle.Weight.BOLD -> tr(R.string.mtl_w_bold, "Bold"); MangaTlStyle.Weight.BLACK -> tr(R.string.mtl_w_black, "Heavy")
                    }, st.weight == w, "tl_weight_${w.key}") { st = st.copy(weight = w) }
                }
                TlLabel(tr(R.string.mtl_align, "Alignment"))
                FlowRow {
                    TlChip(tr(R.string.mtl_a_start, "Start"), st.align == MangaTlStyle.Align.START, "tl_align_start") { st = st.copy(align = MangaTlStyle.Align.START) }
                    TlChip(tr(R.string.mtl_a_center, "Centre"), st.align == MangaTlStyle.Align.CENTER, "tl_align_center") { st = st.copy(align = MangaTlStyle.Align.CENTER) }
                    TlChip(tr(R.string.mtl_a_end, "End"), st.align == MangaTlStyle.Align.END, "tl_align_end") { st = st.copy(align = MangaTlStyle.Align.END) }
                }
                TlLabel(tr(R.string.mtl_color, "Text colour"))
                FlowRow { for (c in MangaTlStyle.TEXT_COLORS) Swatch(c, st.color == c, "tl_color_%08X".format(c)) { st = st.copy(color = c) } }
                TlLabel(tr(R.string.mtl_fill, "Bubble fill"))
                FlowRow { for (c in MangaTlStyle.FILL_COLORS) Swatch(c, st.fill == c, "tl_fill_%08X".format(c)) { st = st.copy(fill = c) } }
                Text("${st.fillAlpha} %", color = TextPrimary, fontSize = 13.sp)
                Slider(st.fillAlpha.toFloat(), { st = st.copy(fillAlpha = (it.toInt() / 5 * 5).coerceIn(0, 100)) }, valueRange = 0f..100f, modifier = Modifier.testTag("tl_fill_alpha"))
                Spacer(Modifier.height(4.dp))
                TlNote(tr(R.string.mtl_font_note, "Extra fonts are free Google Fonts, downloaded by the system on first use."))
            }
        },
    )
}

@Composable
private fun Swatch(argb: Long, on: Boolean, tag: String, click: () -> Unit) {
    Box(Modifier.padding(end = 8.dp, bottom = 6.dp).size(32.dp).background(Color(argb.toInt()), yuRound(16))
        .border(if (on) 3.dp else 1.dp, if (on) SpotifyGreen else Color.White.copy(alpha = 0.4f), yuRound(16))
        .clickable(onClick = click).testTag(tag).semantics { selected = on })
}
