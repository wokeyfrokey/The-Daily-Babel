package com.dailybabel.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Semantic color tokens (spec 04 §3.1).
 *
 * This is the ONLY file allowed to contain raw `Color(0x...)` values.
 * Names are platform-agnostic on purpose so they map 1:1 to future SwiftUI
 * environment values and Web CSS variables (`--babel-paper-base`).
 */
@Immutable
data class BabelColors(
    val paperBase: Color,
    val paperElevated: Color,
    val paperSubtle: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkHairline: Color,
    val redPenAccent: Color,
    val stampGreen: Color,
    val hintAmber: Color,
    val strokeGhost: Color
)

/** Default palette: Morning Newsprint. */
val MorningNewsprintColors = BabelColors(
    paperBase = Color(0xFFFAF8F5),
    paperElevated = Color(0xFFFFFFFF),
    paperSubtle = Color(0xFFF0ECE4),
    inkPrimary = Color(0xFF1A1A1A),
    inkSecondary = Color(0xFF52504C),
    inkHairline = Color(0xFFD6D1C7),
    redPenAccent = Color(0xFFC62828),
    stampGreen = Color(0xFF2E6F40),
    hintAmber = Color(0xFFB87300),
    strokeGhost = Color(0xFFD8D4CC)
)
