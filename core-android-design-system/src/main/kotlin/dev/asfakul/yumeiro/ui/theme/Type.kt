/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.asfakul.yumeiro.designsystem.R
import dev.asfakul.yumeiro.designsystem.TypeScale
import dev.asfakul.yumeiro.designsystem.TypeToken

/** Manrope (SIL OFL 1.1), bundled as static instances so text renders identically offline. */
val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/** Unbounded (SIL OFL 1.1) — wide, geometric display face for titles and hero text. */
val Unbounded = FontFamily(
    Font(R.font.unbounded_500, FontWeight.Medium),
    Font(R.font.unbounded_600, FontWeight.SemiBold),
    Font(R.font.unbounded_700, FontWeight.Bold),
    Font(R.font.unbounded_800, FontWeight.ExtraBold),
)

// "夢色 editorial" type system (R5). Unbounded — the wide wordmark face — sets page titles and
// section headings so Yumeiro reads like a magazine masthead; Manrope carries everything you
// read. The scale is deliberately compact (phone-first, 8dp rhythm): 26 / 22 / 18 / 16 / 14 / 13 / 12.
/**
 * R28-24: Unbounded draws Latin letters only for Western European languages (no Cyrillic, no Vietnamese tones, no
 * Turkish ğ/ş, no Polish ą/ł). Headings in those languages use Manrope, which has them, so a title never mixes two
 * faces letter by letter. Other scripts (Bangla, Arabic, CJK...) come from the system fonts in either case. The
 * language is fixed for the life of the process (a language change restarts the app), so this is read once.
 */
internal fun displayFaceFor(language: String): FontFamily =
    if (language in setOf("ru", "uk", "be", "bg", "sr", "mk", "kk", "ky", "tr", "az", "pl", "cs", "sk", "ro", "hu", "hr", "sl", "lt", "lv", "vi"))
        Manrope else Unbounded

/** The heading face for this process's language (see [displayFaceFor]). */
val DisplayFace: FontFamily by lazy { displayFaceFor(java.util.Locale.getDefault().language) }

/** Restructure P1-4: a type-scale token from `:core-android-design-system` as the app's text style (bundled fonts). */
internal fun TypeToken.style(): TextStyle = TextStyle(
    fontFamily = if (face == TypeToken.Face.HEADING) DisplayFace else Manrope, fontWeight = weight, fontSize = size.sp,
    lineHeight = line.sp, letterSpacing = tracking.em,
)

/** Display style for hero titles ("For You", artist names, big numbers). */
val DisplayStyle = TypeScale.display.style()

/** Overline style used for "NOW PLAYING", "CONTINUE LISTENING", section eyebrows. */
val OverlineStyle = TypeScale.overline.style()

/** Section heading on Home and tab pages (Unbounded, 16sp). */
val SectionTitleStyle = TypeScale.sectionTitle.style()

/** Page title in the top bar (Unbounded). */
val PageTitleStyle = TypeScale.pageTitle.style()
val PageTitleCompactStyle = TypeScale.pageTitleCompact.style()

// r31c item 2 (font audit): the scale sat 1-2 sp under AnymeX / SkyStream / Material (titleLarge 20-22, body 14,
// label 14); moved to their average. Numbers and sources in the docs repo, audits/AUDIT_R31C_M.md.
// r33 item 25 (size audit): one step under the r31c average, the owner asked for slightly smaller text, tabs, buttons
// and icons than AnymeX / Zangetsu; body text keeps 15 / 14 / 12 so reading stays comfortable. docs: AUDIT_SIZES.md.
// Restructure P1-4: the numbers are in [TypeScale] (`:core-android-design-system`), unchanged.
val Typography = Typography(
    displaySmall = TypeScale.displaySmall.style(),
    headlineLarge = TypeScale.headlineLarge.style(),
    headlineMedium = TypeScale.headlineMedium.style(),
    headlineSmall = TypeScale.headlineSmall.style(),
    titleLarge = TypeScale.titleLarge.style(),
    titleMedium = TypeScale.titleMedium.style(),
    titleSmall = TypeScale.titleSmall.style(),
    bodyLarge = TypeScale.bodyLarge.style(),
    bodyMedium = TypeScale.bodyMedium.style(),
    bodySmall = TypeScale.bodySmall.style(),
    labelLarge = TypeScale.labelLarge.style(),
    labelMedium = TypeScale.labelMedium.style(),
    labelSmall = TypeScale.labelSmall.style(),
)
