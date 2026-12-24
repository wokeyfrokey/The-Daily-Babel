package com.dailybabel.android.ui.components.newspaper

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import com.dailybabel.android.R
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Paper elevation tiers for Figma MCP broadsheet surfaces.
 */
enum class PaperElevationLevel {
    Base,
    Elevated,
    Recessed,
}

/**
 * Tiles the 512x512 `bg_paper_grain.webp` at a low alpha behind content, over
 * whatever surface color the modifier chain already painted.
 */
@Composable
fun Modifier.paperGrainOverlay(
    alpha: Float = BabelTheme.surfaces.paperGrainAlpha,
): Modifier = tiledTextureOverlay(this, painterResource(R.drawable.bg_paper_grain), alpha)

/**
 * Tiles the 512x512 `bg_desk_mat.webp` behind a desk/press surface so the
 * physical mat reads as fabric under the paper sheets.
 */
@Composable
fun Modifier.deskMatTextureOverlay(
    alpha: Float = BabelTheme.surfaces.deskMatTextureAlpha,
): Modifier = tiledTextureOverlay(this, painterResource(R.drawable.bg_desk_mat), alpha)

private fun tiledTextureOverlay(base: Modifier, painter: Painter, alpha: Float): Modifier =
    base.drawBehind {
        val tile = painter.intrinsicSize
        if (tile.width <= 0f || tile.height <= 0f || size.width <= 0f || size.height <= 0f) {
            return@drawBehind
        }
        with(painter) {
            var y = 0f
            while (y < size.height) {
                var x = 0f
                while (x < size.width) {
                    // Painter.draw has no offset parameter; shift the canvas
                    // so each tile lands at (x, y) in the repeated grid.
                    translate(x, y) {
                        draw(size = tile, alpha = alpha)
                    }
                    x += tile.width
                }
                y += tile.height
            }
        }
    }

/**
 * Wraps a container with token-driven paper stock, hairline rule border, and
 * elevation without altering child layout constraints.
 */
@Composable
fun Modifier.paperSheet(
    elevationLevel: PaperElevationLevel = PaperElevationLevel.Elevated,
    shape: Shape = BabelTheme.shapes.card,
): Modifier {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val surfaces = BabelTheme.surfaces

    val background = when (elevationLevel) {
        PaperElevationLevel.Base -> colors.paperBase
        PaperElevationLevel.Elevated -> colors.paperElevated
        PaperElevationLevel.Recessed -> colors.paperRecessed
    }
    val elevation = when (elevationLevel) {
        PaperElevationLevel.Base -> surfaces.paperElevationBase
        PaperElevationLevel.Elevated -> surfaces.paperElevationElevated
        PaperElevationLevel.Recessed -> surfaces.paperElevationRecessed
    }

    return this
        .shadow(elevation = elevation, shape = shape, clip = false)
        .clip(shape)
        .background(color = background, shape = shape)
        .border(width = spacing.hairlineRule, color = colors.ruleHairline, shape = shape)
}

/**
 * Attaches strictly to `Text` / `FuriganaRubyText` glyph nodes.
 *
 * Reserves [com.dailybabel.android.ui.theme.BabelSpacing.printedTextBleedPadding]
 * internal padding so offscreen glyph bleed never clips strokes, and skips
 * draw effects when [enabled] is false (`enabled = !isDragging`) for smooth
 * 60/120fps dragging.
 */
@Composable
fun Modifier.printedTextInk(
    bleedStrength: Float = BabelTheme.surfaces.inkBleedStrength,
    grainStrength: Float = BabelTheme.surfaces.inkGrainStrength,
    enabled: Boolean = true,
): Modifier {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val padded = this.padding(spacing.printedTextBleedPadding)
    if (!enabled) return padded

    val clampedBleed = bleedStrength.coerceIn(0f, 0.25f)
    val clampedGrain = grainStrength.coerceIn(0f, 0.25f)

    return padded
        .graphicsLayer {
            compositingStrategy = CompositingStrategy.Auto
        }
        .drawBehind {
            if (clampedBleed > 0f) {
                val offsetPx = spacing.printedTextBleedPadding.toPx() * 0.5f
                drawRect(
                    color = colors.inkBlotAccent.copy(alpha = clampedBleed * 0.12f),
                    topLeft = Offset(-offsetPx, 0f),
                    size = size,
                )
            }
            if (clampedGrain > 0f) {
                drawLine(
                    color = colors.inkBlotAccent.copy(alpha = clampedGrain * 0.15f),
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = spacing.printedTextBleedPadding.toPx(),
                )
            }
        }
}

/**
 * Non-interactive decorative ink-blot hook (`drawBehind`). Never intercepts
 * touch events or shifts layout bounds.
 */
@Composable
fun Modifier.inkBlotDecoration(
    seed: Int = 0,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val blotAlpha = BabelTheme.surfaces.inkBlotAlpha

    return this.drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        val xFactor = ((seed * 37 + 13).mod(80) + 10) / 100f
        val yFactor = ((seed * 53 + 7).mod(70) + 15) / 100f
        val baseRadius = spacing.sm.toPx()
        val secondaryRadius = spacing.xs.toPx()
        val center = Offset(size.width * xFactor, size.height * yFactor)
        drawCircle(
            color = colors.inkBlotAccent.copy(alpha = blotAlpha),
            radius = baseRadius,
            center = center,
        )
        drawCircle(
            color = colors.inkBlotAccent.copy(alpha = blotAlpha * 0.7f),
            radius = secondaryRadius,
            center = Offset(
                (center.x + spacing.md.toPx()).coerceAtMost(size.width),
                (center.y - spacing.xs.toPx()).coerceAtLeast(0f),
            ),
        )
    }
}
