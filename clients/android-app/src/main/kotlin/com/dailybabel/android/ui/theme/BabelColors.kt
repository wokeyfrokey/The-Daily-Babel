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
    val strokeGhost: Color,
    // --- Figma MCP newspaper semantic aliases/slots ---
    val deskMatBase: Color = paperSubtle,
    val paperRecessed: Color = paperSubtle,
    val paperEdgeShadow: Color = inkHairline,
    val inkMuted: Color = inkSecondary,
    val inkBlotAccent: Color = inkPrimary,
    val stampSuccess: Color = stampGreen,
    val ruleHairline: Color = inkHairline,
)

/**
 * Default palette: Morning Newsprint (warm daylight broadsheet).
 *
 * The paper stays warm and the ink stays near-black; red pen carries errors and
 * the masthead accent, green carries "Published"/valid sockets, amber carries
 * mastery-based hint penalties and Stage-2 start circles.
 */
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
    strokeGhost = Color(0xFFD8D4CC),
    deskMatBase = Color(0xFFE9E3D8),
    paperRecessed = Color(0xFFF0ECE4),
    paperEdgeShadow = Color(0x241A1A1A),
    inkMuted = Color(0xFF52504C),
    inkBlotAccent = Color(0xFF1A1A1A),
    stampSuccess = Color(0xFF2E6F40),
    ruleHairline = Color(0xFFD6D1C7),
)

/**
 * High-contrast palette: Dark Ink (late-night reading desk).
 *
 * Same SEMANTIC slots, inverted luminance, so every screen and primitive
 * re-themes without a single conditional. Accent hues are lifted in lightness
 * to keep WCAG AA contrast on the near-black paper.
 */
val DarkInkColors = BabelColors(
    paperBase = Color(0xFF14130F),
    paperElevated = Color(0xFF1E1C18),
    paperSubtle = Color(0xFF27241E),
    inkPrimary = Color(0xFFF5F2EA),
    inkSecondary = Color(0xFFBDB7AA),
    inkHairline = Color(0xFF3A362F),
    redPenAccent = Color(0xFFFF6B62),
    stampGreen = Color(0xFF6FBF7F),
    hintAmber = Color(0xFFE3AC42),
    strokeGhost = Color(0xFF4A453C),
    deskMatBase = Color(0xFF0E0D0A),
    paperRecessed = Color(0xFF27241E),
    paperEdgeShadow = Color(0x40000000),
    inkMuted = Color(0xFFBDB7AA),
    inkBlotAccent = Color(0xFFF5F2EA),
    stampSuccess = Color(0xFF6FBF7F),
    ruleHairline = Color(0xFF3A362F),
)
