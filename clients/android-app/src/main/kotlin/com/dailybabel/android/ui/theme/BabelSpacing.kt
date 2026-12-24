package com.dailybabel.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing, padding, control sizing, and newspaper hairline tokens (spec 04 §3.3).
 *
 * Feature screens must reference these values; raw `dp` is forbidden there.
 * Graphic-canvas dimensions live here too so `CircleDragStrokeCanvas` can be
 * re-tuned (stroke weight, start-circle radius) without touching a screen.
 */
@Immutable
data class BabelSpacing(
    // --- Layout rhythm ---
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val xxl: Dp = 48.dp,

    // --- Newspaper rules & borders ---
    val hairline: Dp = 1.dp,
    val mastheadRule: Dp = 2.dp,
    val activeSocket: Dp = 2.dp,
    val badgeBorder: Dp = 1.dp,

    // --- Controls ---
    val controlHeight: Dp = 48.dp,
    val iconSmall: Dp = 18.dp,
    val iconMedium: Dp = 24.dp,
    val progressBarHeight: Dp = 6.dp,
    val sheetHandleWidth: Dp = 40.dp,
    val sheetHandleHeight: Dp = 4.dp,

    // --- Tiles ---
    val tileMinHeight: Dp = 52.dp,
    val socketIndicator: Dp = 8.dp,

    // --- Circle-drag stroke canvas ---
    val strokeCanvasInset: Dp = 12.dp,
    val strokeWidthGhost: Dp = 5.dp,
    val strokeWidthInk: Dp = 7.dp,
    val strokeWidthGrid: Dp = 1.dp,
    val startCircleDiameter: Dp = 16.dp,
    val startCircleLabelGap: Dp = 20.dp,

    // --- Minigame visuals ---
    val magnifierBlur: Dp = 10.dp,

    // --- Physical newspaper stack & ink tokens ---
    val paperStackOffset: Dp = 3.dp,
    val paperTiltSmallDeg: Float = 0.6f,
    val paperTiltMediumDeg: Float = 1.2f,
    val hairlineRule: Dp = 1.dp,
    val printedTextBleedPadding: Dp = 1.dp,

    // --- Final parity pass micro-details (Figma desks) ---
    val socketNotchRadius: Dp = 3.dp,
    val loupeDiameter: Dp = 56.dp,
    val anatomyPanelHeight: Dp = 116.dp,
    val linkArcHeight: Dp = 20.dp,
    val labelShadowOffset: Dp = 1.dp,
)
