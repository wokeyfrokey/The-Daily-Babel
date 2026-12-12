package com.dailybabel.android.ui.components

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.dailybabel.android.ui.theme.BabelTheme
import kotlin.math.hypot

/** A point in the normalized `0.0..1.0` KanjiVG sampling space. */
@Immutable
data class StrokePoint(val x: Float, val y: Float)

/** One stroke polyline plus its canonical order (1-based) for numbering. */
@Immutable
data class StrokePath(
    val points: List<StrokePoint>,
    val order: Int
)

private const val SNAP_TOLERANCE = 0.14f
private const val MIN_POINTS_PER_STROKE = 2
private const val GRID_DIVISIONS = 4

/**
 * Circle-Drag stroke canvas (spec 03 §2.3, spec 02 §3).
 *
 * Renders normalized `SvgPathSampler` polylines and forwards the learner's
 * normalized drag trail to [onStrokeDrawn]. Validation (order, tolerance,
 * mastery penalties) belongs to `CircleDragValidator` in `shared/`; this canvas
 * is deliberately dumb and stateless apart from the in-progress trail.
 *
 * Mastery-based visual fade:
 *  - Stage 1 GUIDED: full ghost path + pulsing start circle.
 *  - Stage 2 SEMI: numbered start circles only.
 *  - Stage 3 BLIND: blank grid.
 *
 * @param stage 1, 2, or 3.
 */
@Composable
fun CircleDragStrokeCanvas(
    strokes: List<StrokePath>,
    stage: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    completedStrokes: Int = 0,
    onStrokeDrawn: (List<StrokePoint>) -> Unit = {},
    onWrongOrder: () -> Unit = {}
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = BabelTheme.typography.stampLabel

    val pulseTransition = rememberInfiniteTransition(label = "strokePulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = BabelTheme.motion.strokePulse,
        label = "startCirclePulse"
    )

    val activeStart = strokes
        .getOrNull(completedStrokes.coerceIn(0, strokes.lastIndex.coerceAtLeast(0)))
        ?.points
        ?.firstOrNull()

    var trail by remember(strokes, completedStrokes) { mutableStateOf<List<StrokePoint>>(emptyList()) }
    var committed by remember(strokes) { mutableStateOf<List<List<StrokePoint>>>(emptyList()) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(spacing.strokeCanvasInset)
            .semantics { contentDescription = "Stroke practice grid, stage $stage" }
            .pointerInput(strokes, stage, enabled, completedStrokes) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        // A zero-sized canvas (first frame / preview) has no
                        // meaningful coordinate space; ignore instead of
                        // dividing by zero.
                        if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                        val start = activeStart ?: return@detectDragGestures
                        val point = offset.toNormalized(size.width.toFloat(), size.height.toFloat())
                        if (hypot(point.x - start.x, point.y - start.y) > SNAP_TOLERANCE) {
                            onWrongOrder()
                            trail = emptyList()
                        } else {
                            trail = listOf(point)
                        }
                    },
                    onDrag = { change, _ ->
                        if (trail.isEmpty()) return@detectDragGestures
                        if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                        change.consume()
                        val point = change.position.toNormalized(
                            size.width.toFloat(),
                            size.height.toFloat()
                        )
                        trail = trail + point
                    },
                    onDragEnd = {
                        // `detectDragGestures` only tracks the primary pointer,
                        // so a second finger cannot fork the trail; pointer
                        // cancellation still clears it below.
                        if (trail.size >= MIN_POINTS_PER_STROKE) {
                            committed = committed + listOf(trail)
                            onStrokeDrawn(trail)
                        }
                        trail = emptyList()
                    },
                    onDragCancel = { trail = emptyList() }
                )
            }
    ) {
        drawGrid(colors.inkHairline.copy(alpha = 0.35f), spacing.strokeWidthGrid.toPx())

        if (stage <= 1) {
            strokes.forEach { stroke ->
                drawPolyline(
                    points = stroke.points,
                    color = colors.strokeGhost,
                    width = spacing.strokeWidthGhost.toPx()
                )
            }
        }

        committed.forEach { stroke ->
            drawPolyline(
                points = stroke,
                color = colors.inkPrimary,
                width = spacing.strokeWidthInk.toPx()
            )
        }

        if (trail.size > 1) {
            drawPolyline(
                points = trail,
                color = colors.redPenAccent,
                width = spacing.strokeWidthInk.toPx()
            )
        }

        if (stage <= 2) {
            strokes.forEachIndexed { index, stroke ->
                val start = stroke.points.firstOrNull() ?: return@forEachIndexed
                val center = start.toOffset(size.width, size.height)
                val isNext = index == completedStrokes
                val radius = spacing.startCircleDiameter.toPx() / 2f
                drawCircle(
                    color = if (isNext) colors.hintAmber else colors.inkHairline,
                    radius = radius * if (isNext) pulse else 1f,
                    center = center
                )
                drawCircle(
                    color = colors.paperBase,
                    radius = radius * 0.45f,
                    center = center
                )
                drawStrokeNumber(
                    textMeasurer = textMeasurer,
                    style = labelStyle,
                    order = stroke.order,
                    center = center,
                    radius = radius,
                    color = colors.inkSecondary,
                    gap = spacing.startCircleLabelGap.toPx()
                )
            }
        }
    }
}

private fun Offset.toNormalized(width: Float, height: Float): StrokePoint {
    // Defensive: zero/NaN bounds must never leak NaN into the recorded trail.
    if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) {
        return StrokePoint(0f, 0f)
    }
    return StrokePoint(
        x = (x / width).coerceIn(0f, 1f),
        y = (y / height).coerceIn(0f, 1f)
    )
}

private fun StrokePoint.toOffset(width: Float, height: Float): Offset =
    Offset(x * width, y * height)

private fun DrawScope.drawGrid(color: Color, width: Float) {
    val stepX = size.width / GRID_DIVISIONS
    val stepY = size.height / GRID_DIVISIONS
    for (i in 0..GRID_DIVISIONS) {
        val x = stepX * i
        val y = stepY * i
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = width)
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = width)
    }
}

private fun DrawScope.drawPolyline(points: List<StrokePoint>, color: Color, width: Float) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { index, point ->
        val offset = point.toOffset(size.width, size.height)
        if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = width, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawStrokeNumber(
    textMeasurer: TextMeasurer,
    style: TextStyle,
    order: Int,
    center: Offset,
    radius: Float,
    color: Color,
    gap: Float
) {
    val layout = textMeasurer.measure(text = order.toString(), style = style)
    drawText(
        textLayoutResult = layout,
        color = color,
        topLeft = Offset(
            x = center.x - layout.size.width / 2f,
            y = center.y - radius - gap - layout.size.height / 2f
        )
    )
}

