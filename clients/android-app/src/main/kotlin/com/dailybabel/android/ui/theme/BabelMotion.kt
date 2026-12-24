package com.dailybabel.android.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.IntSize

/**
 * Centralized motion tokens (spec 04 §4).
 *
 * Feature screens must never declare their own `spring()`/`tween()` calls — they
 * consume these presets so game feel can be tuned in one file.
 */
@Immutable
data class BabelMotion(
    /** Tactile tile snap into a valid Headline Press socket. */
    val socketSnap: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    ),
    /** Horizontal shake on wrong grammar attachment or wrong stroke order. */
    val errorReject: TweenSpec<Float> = tween(
        durationMillis = 280,
        easing = FastOutSlowInEasing
    ),
    /** Peak translation (px) of [errorReject]; screens pass it straight to graphicsLayer. */
    val errorShakeAmplitude: Float = 14f,
    /** Elevation & scale lift while dragging a word tile from the Typesetter Tray. */
    val tileLift: SpringSpec<Float> = spring(stiffness = Spring.StiffnessHigh),
    /** "Published" / block-complete ink stamp slam. */
    val stampSlam: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    ),
    /** Gentle pulse on the active Circle-Drag stroke start dot. */
    val strokePulseDurationMs: Int = 900,
    /** Infinite reverse pulse preset consumed by the stroke canvas. */
    val strokePulse: InfiniteRepeatableSpec<Float> = infiniteRepeatable(
        animation = tween(durationMillis = strokePulseDurationMs),
        repeatMode = RepeatMode.Reverse
    ),
    /** Standard UI fade/expand (Word Anatomy sheet, furigana toggle). */
    val standardTransition: TweenSpec<Float> = tween(durationMillis = 200),
    /** Kanji Magnifier blur -> sharp reveal. */
    val focusReveal: TweenSpec<Float> = tween(durationMillis = 420),
    /** Newspaper progress-bar fill; deliberately slower than a tile snap. */
    val progressFill: TweenSpec<Float> = tween(
        durationMillis = 360,
        easing = FastOutSlowInEasing
    ),
    // --- Figma MCP newspaper motion slots ---
    /** Paper sheet entry transition across pages and modals. */
    val paperSlideIn: TweenSpec<Float> = tween(
        durationMillis = 260,
        easing = FastOutSlowInEasing
    ),
    /** Broadsheet page-turn transition between routes (snappy <= 280ms). */
    val pageTurnTransition: TweenSpec<Float> = tween(
        durationMillis = 240,
        easing = FastOutSlowInEasing
    ),
    /** Letter-block lift physics while dragging or pressing. */
    val letterBlockLift: SpringSpec<Float> = spring(stiffness = Spring.StiffnessHigh),
    /** Letter-block snap physics into a socket. */
    val letterBlockSnap: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    ),
    /** Tray reflow glide when a tile is picked up, placed, or popped back. */
    val trayReflow: FiniteAnimationSpec<IntSize> = tween(
        durationMillis = 200,
        easing = FastOutSlowInEasing
    ),
    /** Typewriter decorative character reveal cadence (ms/char). */
    val typewriterCharDelayMs: Long = 18L,
)
