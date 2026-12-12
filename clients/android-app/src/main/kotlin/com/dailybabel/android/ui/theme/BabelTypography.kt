package com.dailybabel.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Japanese-first type scale (spec 04 §3.2).
 *
 * Milestone 0 uses platform Serif/Sans placeholders. The subsetted Noto Serif JP
 * and Noto Sans JP faces arrive with the Milestone 1 font pipeline and will be
 * exposed here as a `Res.font`-backed FontFamily — feature screens stay untouched.
 */
@Immutable
data class BabelTypography(
    val masthead: TextStyle,
    val headline: TextStyle,
    val articleBody: TextStyle,
    val kanjiDisplay: TextStyle,
    val furiganaRuby: TextStyle,
    val uiLabel: TextStyle,
    val microDiagnostic: TextStyle
)

private val EditorialSerif = FontFamily.Serif
private val EditorialSans = FontFamily.SansSerif

val MorningNewsprintTypography = BabelTypography(
    masthead = TextStyle(
        fontFamily = EditorialSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp
    ),
    headline = TextStyle(
        fontFamily = EditorialSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    articleBody = TextStyle(
        fontFamily = EditorialSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 32.sp
    ),
    kanjiDisplay = TextStyle(
        fontFamily = EditorialSans,
        fontWeight = FontWeight.Medium,
        fontSize = 40.sp,
        lineHeight = 48.sp
    ),
    furiganaRuby = TextStyle(
        fontFamily = EditorialSans,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp
    ),
    uiLabel = TextStyle(
        fontFamily = EditorialSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    microDiagnostic = TextStyle(
        fontFamily = EditorialSans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
)
