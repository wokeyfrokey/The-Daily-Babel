package com.dailybabel.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Central artwork slot registry (Figma 43:401 "Components & Asset Slots").
 *
 * Every hand-drawn asset name in the Figma file gets a slot here. While the
 * real LinoWorx exports are pending, slots render a procedural ink fallback
 * so the UI never falls back to stock Material icons. When a real asset lands
 * in `res/drawable-nodpi/`, register a `painterResource(...)` for its slot in
 * [artworkPainters] and every call site picks it up unchanged.
 */
object BabelArtwork {
    // Navigation chrome glyphs.
    const val NAV_HOME = "nav_home"
    const val NAV_SCRIPT = "nav_script"
    const val NAV_NEWSPAPER = "nav_newspaper"
    const val NAV_RIP = "nav_therip"
    const val NAV_LIBRARY = "nav_library"

    // Pending re-exports (512×512 tileable / 1080×220 / 252×256 / stamps):
    // bg_paper_grain, bg_desk_mat, img_masthead_banner,
    // char_{hana,ken,zack,joshua,aaron,alphonse}_{idle,think,celeb},
    // stamp_{published,sealed,rejected,urgent,archive,check,rip}.
}

/**
 * Slot name → real painter overrides. Empty while the art pipeline is pending;
 * populate with `BabelArtwork.NAV_HOME to painterResource(R.drawable.ic_nav_home)`
 * once the Figma exports are committed.
 */
private val artworkPainters: Map<String, Painter> = emptyMap()

/**
 * Renders [slot]: the registered real asset when present, otherwise a
 * procedural ink-splat glyph tinted with [tint] at [size] (defaults to the
 * `iconMedium` token).
 */
@Composable
fun BabelArtworkIcon(
    slot: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = BabelTheme.colors.inkPrimary,
    iconSize: Dp = BabelTheme.spacing.iconMedium,
) {
    val painter = artworkPainters[slot]
    if (painter != null) {
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier.size(iconSize),
        )
        return
    }
    Canvas(modifier = modifier.size(iconSize)) {
        val unit = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        // Irregular primary blot: overlapping circles offset around the center.
        val lobes = when (slot) {
            BabelArtwork.NAV_HOME -> listOf(
                Offset(0f, 0.05f) to 0.62f,
                Offset(0.30f, -0.18f) to 0.40f,
                Offset(-0.28f, 0.22f) to 0.36f,
            )
            BabelArtwork.NAV_SCRIPT -> listOf(
                Offset(-0.18f, -0.22f) to 0.40f,
                Offset(0.10f, 0.12f) to 0.52f,
                Offset(0.28f, 0.40f) to 0.28f,
            )
            BabelArtwork.NAV_NEWSPAPER -> listOf(
                Offset(0f, -0.10f) to 0.55f,
                Offset(-0.32f, 0.18f) to 0.32f,
                Offset(0.34f, 0.20f) to 0.30f,
            )
            BabelArtwork.NAV_RIP -> listOf(
                Offset(0f, 0f) to 0.48f,
                Offset(0.38f, -0.34f) to 0.22f,
                Offset(-0.36f, 0.30f) to 0.20f,
                Offset(0.30f, 0.38f) to 0.18f,
            )
            else -> listOf(
                Offset(0f, 0f) to 0.55f,
                Offset(-0.30f, -0.26f) to 0.26f,
                Offset(0.32f, 0.24f) to 0.24f,
            )
        }
        lobes.forEach { (offset, radius) ->
            drawCircle(
                color = tint,
                radius = unit * radius,
                center = center + Offset(offset.x * unit, offset.y * unit),
            )
        }
        // Two satellite splatter dots for the hand-stamped feel.
        drawCircle(color = tint, radius = unit * 0.12f, center = center + Offset(unit * 0.78f, -unit * 0.60f))
        drawCircle(color = tint, radius = unit * 0.09f, center = center + Offset(-unit * 0.70f, unit * 0.72f))
    }
}
