package com.dailybabel.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Surface, ink-bleed, and paper-grain tokens for Figma MCP newspaper styling.
 */
@Immutable
data class BabelSurfaceTokens(
    val paperElevationBase: Dp = 0.dp,
    val paperElevationElevated: Dp = 1.dp,
    val paperElevationRecessed: Dp = 0.dp,
    val inkBleedPadding: Dp = 1.dp,
    val inkBleedStrength: Float = 0.08f,
    val inkGrainStrength: Float = 0.04f,
    val inkBlotAlpha: Float = 0.05f,
    /** Alpha for the tiled `bg_paper_grain` layer painted over paper surfaces. */
    val paperGrainAlpha: Float = 0.05f,
    /** Alpha for the tiled `bg_desk_mat` layer painted under paper frames. */
    val deskMatTextureAlpha: Float = 0.10f,
)

private val LocalBabelColors = staticCompositionLocalOf { MorningNewsprintColors }
private val LocalBabelTypography = staticCompositionLocalOf { MorningNewsprintTypography }
private val LocalBabelSpacing = staticCompositionLocalOf { BabelSpacing() }
private val LocalBabelShapes = staticCompositionLocalOf { BabelShapes() }
private val LocalBabelMotion = staticCompositionLocalOf { BabelMotion() }
private val LocalBabelSurfaces = staticCompositionLocalOf { BabelSurfaceTokens() }

/**
 * The Daily Babel design system provider.
 *
 * Mirrors the `MaterialTheme` ergonomics but owns the entire visual identity.
 * Material 3 is still wrapped so its accessibility, ripple, and bottom-sheet
 * mechanics inherit the same palette instead of flashing default purple.
 *
 * Pass [darkTheme] = true for the high-contrast Dark Ink palette.
 */
@Composable
fun BabelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    colors: BabelColors = if (darkTheme) DarkInkColors else MorningNewsprintColors,
    typography: BabelTypography = MorningNewsprintTypography,
    spacing: BabelSpacing = BabelSpacing(),
    shapes: BabelShapes = BabelShapes(),
    motion: BabelMotion = BabelMotion(),
    surfaces: BabelSurfaceTokens = BabelSurfaceTokens(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalBabelColors provides colors,
        LocalBabelTypography provides typography,
        LocalBabelSpacing provides spacing,
        LocalBabelShapes provides shapes,
        LocalBabelMotion provides motion,
        LocalBabelSurfaces provides surfaces,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(dark = darkTheme)
        ) {
            content()
        }
    }
}

/**
 * Bridge the semantic tokens onto the handful of Material slots our primitives
 * do not override (text fields, sheet scrims, ripples, text selection).
 */
private fun BabelColors.toMaterialColorScheme(dark: Boolean) =
    if (dark) {
        darkColorScheme(
            primary = inkPrimary,
            onPrimary = paperBase,
            secondary = stampGreen,
            onSecondary = paperBase,
            background = paperBase,
            onBackground = inkPrimary,
            surface = paperElevated,
            onSurface = inkPrimary,
            surfaceVariant = paperSubtle,
            onSurfaceVariant = inkSecondary,
            outline = inkHairline,
            error = redPenAccent,
            onError = paperBase
        )
    } else {
        lightColorScheme(
            primary = inkPrimary,
            onPrimary = paperBase,
            secondary = stampGreen,
            onSecondary = paperElevated,
            background = paperBase,
            onBackground = inkPrimary,
            surface = paperElevated,
            onSurface = inkPrimary,
            surfaceVariant = paperSubtle,
            onSurfaceVariant = inkSecondary,
            outline = inkHairline,
            error = redPenAccent,
            onError = paperElevated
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

    val surfaces: BabelSurfaceTokens
        @Composable @ReadOnlyComposable get() = LocalBabelSurfaces.current
}
