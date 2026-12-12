package com.dailybabel.android.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalBabelColors = staticCompositionLocalOf { MorningNewsprintColors }
private val LocalBabelTypography = staticCompositionLocalOf { MorningNewsprintTypography }
private val LocalBabelSpacing = staticCompositionLocalOf { BabelSpacing() }
private val LocalBabelShapes = staticCompositionLocalOf { BabelShapes() }
private val LocalBabelMotion = staticCompositionLocalOf { BabelMotion() }

/**
 * The Daily Babel design system provider.
 *
 * Mirrors the `MaterialTheme` ergonomics but owns the entire visual identity.
 * Material 3 remains only for accessibility/ripple/sheet mechanics.
 */
@Composable
fun BabelTheme(
    colors: BabelColors = MorningNewsprintColors,
    typography: BabelTypography = MorningNewsprintTypography,
    spacing: BabelSpacing = BabelSpacing(),
    shapes: BabelShapes = BabelShapes(),
    motion: BabelMotion = BabelMotion(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalBabelColors provides colors,
        LocalBabelTypography provides typography,
        LocalBabelSpacing provides spacing,
        LocalBabelShapes provides shapes,
        LocalBabelMotion provides motion,
        content = content
    )
}

/**
 * Token accessor — the Compose equivalent of a stylesheet.
 *
 * Usage inside feature screens: `BabelTheme.colors.inkPrimary`,
 * `BabelTheme.spacing.md`, `BabelTheme.motion.socketSnap`.
 */
object BabelTheme {
    val colors: BabelColors
        @Composable @ReadOnlyComposable get() = LocalBabelColors.current

    val typography: BabelTypography
        @Composable @ReadOnlyComposable get() = LocalBabelTypography.current

    val spacing: BabelSpacing
        @Composable @ReadOnlyComposable get() = LocalBabelSpacing.current

    val shapes: BabelShapes
        @Composable @ReadOnlyComposable get() = LocalBabelShapes.current

    val motion: BabelMotion
        @Composable @ReadOnlyComposable get() = LocalBabelMotion.current
}
