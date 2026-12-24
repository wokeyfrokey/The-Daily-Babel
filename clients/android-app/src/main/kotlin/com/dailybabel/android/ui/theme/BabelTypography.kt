package com.dailybabel.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dailybabel.android.R

/**
 * Japanese-first type scale (spec 04 §3.2).
 *
 * Noto Serif JP carries the editorial voice (masthead, headlines, article body);
 * Noto Sans JP carries UI chrome, ruby furigana, and the large kanji/kana
 * display so radicals stay legible at small optical sizes.
 *
 * NOTE(M3 fonts): the subsetted `.ttf` files are produced by the font pipeline
 * and land in `res/font/` (owned by the content/build worker). Until then the
 * platform Serif/Sans families stand in behind the same *named* families, so
 * swapping to the generated subsets is confined to the two private val lines
 * (`NotoSerifJp` / `NotoSansJp`) below and zero changes in feature screens.
 *
 * M5 swap (after merging laboratory-workspace):
 *   1. Replace the two `FontFamily.Serif` / `FontFamily.SansSerif` lines with
 *      `FontFamily(Font(R.font.noto_serif_jp_subset))` and
 *      `FontFamily(Font(R.font.noto_sans_jp_subset))`.
 *   2. Add `import androidx.compose.ui.text.font.Font` and
 *      `import com.dailybabel.android.R`.
 * No other file changes; every screen reads these via `BabelTheme.typography`.
 */
@Immutable
data class BabelTypography(
    val masthead: TextStyle,
    val headline: TextStyle,
    val articleBody: TextStyle,
    val kanjiDisplay: TextStyle,
    val kanaTile: TextStyle,
    val wordTile: TextStyle,
    val furiganaRuby: TextStyle,
    val uiLabel: TextStyle,
    val stampLabel: TextStyle,
    val microDiagnostic: TextStyle,
    /**
     * Figma `chromeLabel` (Noto Sans JP 11 / 700 / 16): single-line operational
     * chrome — nav tabs, button labels, hint triggers.
     */
    val chromeLabel: TextStyle = TextStyle(
        fontFamily = NotoSansJp,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 16.sp
    ),
    /**
     * Figma `boardMeta` (Noto Sans JP 12 / 700 / 18, letter-spacing 8%):
     * uppercase board meta — drop-zone labels, counters, eyebrow rules.
     */
    val boardMeta: TextStyle = TextStyle(
        fontFamily = NotoSansJp,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        // Figma letter-spacing 8% of the 12sp em size.
        letterSpacing = 1.sp
    )
)

private val NotoSerifJp = FontFamily(Font(R.font.noto_serif_jp_subset))
private val NotoSansJp = FontFamily(Font(R.font.noto_sans_jp_subset))

val MorningNewsprintTypography = BabelTypography(
    masthead = TextStyle(
        fontFamily = NotoSerifJp,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headline = TextStyle(
        fontFamily = NotoSerifJp,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    articleBody = TextStyle(
        fontFamily = NotoSerifJp,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        // Extra leading deliberately reserves room for ruby furigana.
        lineHeight = 32.sp
    ),
    kanjiDisplay = TextStyle(
        fontFamily = NotoSansJp,
        fontWeight = FontWeight.Medium,
        fontSize = 40.sp,
        lineHeight = 48.sp
    ),
    kanaTile = TextStyle(
        fontFamily = NotoSansJp,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 30.sp
    ),
    wordTile = TextStyle(
        fontFamily = NotoSerifJp,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    furiganaRuby = TextStyle(
        fontFamily = NotoSansJp,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp
    ),
    uiLabel = TextStyle(
        fontFamily = NotoSansJp,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    stampLabel = TextStyle(
        fontFamily = NotoSansJp,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 14.sp
    ),
    microDiagnostic = TextStyle(
        fontFamily = NotoSansJp,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
)
