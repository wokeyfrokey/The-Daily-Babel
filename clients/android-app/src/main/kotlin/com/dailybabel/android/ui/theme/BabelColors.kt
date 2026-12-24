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
    // --- Brand spot-ink (moodboard 1:59): 70% Orange CTA, 30% Teal audio ---
    val brandOrange50: Color = Color(0xFFFFF1E7),
    val brandOrange200: Color = Color(0xFFEFAD7E),
    val brandOrange500: Color = Color(0xFFDC7845),
    val brandOrange700: Color = Color(0xFF9D3D1A),
    val brandTeal50: Color = Color(0xFFE9F3F0),
    val brandTeal500: Color = Color(0xFF3E8D84),
    val brandTeal700: Color = Color(0xFF235E59),
    val brandTeal900: Color = Color(0xFF153B38),
)

/**
 * Default palette: Morning Newsprint (warm daylight broadsheet).
 *
 * Synced to the verified Figma `MorningNewsprint` tokens. The paper stays warm
 * and the ink stays near-black; red pen carries errors and the masthead accent,
 * green carries "Published"/valid sockets, amber carries mastery-based hint
 * penalties and Stage-2 start circles. Brand spot inks follow the moodboard
 * direction: orange carries CTAs and selected tiles, teal carries audio chips.
 */
val MorningNewsprintColors = BabelColors(
    paperBase = Color(0xFFFAF8F5),
    paperElevated = Color(0xFFFDFCFB),
    paperSubtle = Color(0xFFECE8DF),
    inkPrimary = Color(0xFF1A1A1A),
    inkSecondary = Color(0xFF524F49),
    inkHairline = Color(0xFFE2DDD3),
    redPenAccent = Color(0xFFC62828),
    stampGreen = Color(0xFF2E7D32),
    hintAmber = Color(0xFFB87300),
    strokeGhost = Color(0xFFD8D4CC),
    deskMatBase = Color(0xFFE9E3D8),
    paperRecessed = Color(0xFFECE8DF),
    paperEdgeShadow = Color(0x241A1A1A),
    inkMuted = Color(0xFF6E665C),
    inkBlotAccent = Color(0xFF1A1A1A),
    stampSuccess = Color(0xFF2E7D32),
    ruleHairline = Color(0xFFE2DDD3),
    brandOrange50 = Color(0xFFFFF1E7),
    brandOrange200 = Color(0xFFEFAD7E),
    brandOrange500 = Color(0xFFDC7845),
    brandOrange700 = Color(0xFF9D3D1A),
    brandTeal50 = Color(0xFFE9F3F0),
    brandTeal500 = Color(0xFF3E8D84),
    brandTeal700 = Color(0xFF235E59),
    brandTeal900 = Color(0xFF153B38),
)

/**
 * High-contrast palette: Dark Ink (late-night reading desk).
 *
 * Same SEMANTIC slots, inverted luminance, so every screen and primitive
 * re-themes without a single conditional. Accent hues are lifted in lightness
 * to keep WCAG AA contrast on the near-black paper. The brand spot inks are
 * mode-independent mid-luminance hues and inherit their token defaults; a
 * dedicated dark brand pass waits on the dark-mode decision.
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
