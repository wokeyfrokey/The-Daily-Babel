package com.dailybabel.android.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Editorial shapes (spec 04 §3.3): crisp print corners plus a dedicated
 * `tornPaper` slot so THE RIP clipping treatment changes in exactly one place.
 */
@Immutable
data class BabelShapes(
    val card: Shape = RoundedCornerShape(2.dp),
    val tile: Shape = RoundedCornerShape(4.dp),
    val sheet: Shape = RoundedCornerShape(4.dp),
    val stamp: Shape = RoundedCornerShape(2.dp),
    /**
     * THE RIP clipping shape: a rectangular clipping whose bottom edge is a
     * hand-torn sawtooth. Implemented as a [TornPaperShape] so any clipping
     * surface (cards, badges, sheets) inherits it.
     */
    val tornPaperShape: Shape = TornPaperShape(teeth = 12, depth = 8.dp)
)

/**
 * A rectangular outline with a jagged "torn from the newspaper" bottom edge.
 *
 * The tear is deterministic (alternating tooth heights) so it does not shimmer
 * during recomposition, and it scales its tooth width with the component size.
 */
class TornPaperShape(
    private val teeth: Int = 12,
    private val depth: androidx.compose.ui.unit.Dp = 8.dp
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        // Guard the first-measure pass: a 0×0 (or non-finite) surface has no
        // meaningful outline and must not produce NaN path coordinates.
        if (!size.width.isFinite() || !size.height.isFinite() ||
            size.width <= 0f || size.height <= 0f
        ) {
            return Outline.Generic(Path())
        }
        val tearDepth = with(density) { depth.toPx() }
            .coerceIn(0f, size.height / 3f)
        val toothCount = teeth.coerceAtLeast(1)
        val toothWidth = size.width / toothCount
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - tearDepth)
            var x = size.width
            var tooth = 0
            while (x > 0f && tooth < toothCount) {
                val nextX = (x - toothWidth).coerceAtLeast(0f)
                val tipY = if (tooth % 2 == 0) size.height else size.height - tearDepth
                lineTo(nextX, tipY)
                x = nextX
                tooth++
            }
            lineTo(0f, size.height - tearDepth)
            close()
        }
        return Outline.Generic(path)
    }
}
