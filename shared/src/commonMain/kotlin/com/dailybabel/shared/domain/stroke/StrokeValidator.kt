package com.dailybabel.shared.domain.stroke

import com.dailybabel.shared.domain.srs.MasteryStage
import kotlin.math.sqrt

/**
 * A point in normalized KanjiVG space.
 *
 * KanjiVG viewBox is `0 0 109 109`; every coordinate is divided by
 * [SvgPathSampler.VIEW_BOX_SIZE] so geometry is device-independent.
 */
data class NormalizedPoint(val x: Float, val y: Float) {
    fun distanceTo(other: NormalizedPoint): Float {
        val dx = x - other.x
        val dy = y - other.y
        return sqrt(dx * dx + dy * dy)
    }
}

/** One sampled stroke: an ordered polyline in `0.0f..1.0f` space. */
data class StrokePolyline(val points: List<NormalizedPoint>) {
    init {
        require(points.isNotEmpty()) { "A stroke needs at least one sampled point." }
    }

    val start: NormalizedPoint
        get() = points.first()

    val end: NormalizedPoint
        get() = points.last()

    /** Polyline length in normalized units; drives micro-stroke auto-complete. */
    val length: Float
        get() {
            var total = 0f
            for (index in 1 until points.size) {
                total += points[index - 1].distanceTo(points[index])
            }
            return total
        }
}

/** Mastery-based visual fade for the Circle-Drag canvas (spec 02 §3). */
enum class MasteryVisualMode {
    /** Stage 1: full ghost path + animated start circle. */
    FULL_GHOST_PATH,

    /** Stage 2: numbered start circle only. */
    NUMBERED_START_CIRCLE,

    /** Stage 3: blank grid, validated against stored coordinates. */
    BLANK_GRID,
}

fun MasteryStage.visualMode(): MasteryVisualMode = when (this) {
    MasteryStage.GUIDED -> MasteryVisualMode.FULL_GHOST_PATH
    MasteryStage.SEMI_SCAFFOLDED -> MasteryVisualMode.NUMBERED_START_CIRCLE
    MasteryStage.BLIND_MASTERY -> MasteryVisualMode.BLANK_GRID
}

/** Feedback emitted for every touch routed through a [StrokeSession]. */
sealed interface StrokeFeedback {
    /** The touch advanced the progress pointer inside the active stroke. */
    data class PointAccepted(val strokeIndex: Int, val pointIndex: Int) : StrokeFeedback

    /** The active stroke reached its last sampled point. */
    data class StrokeCompleted(val strokeIndex: Int) : StrokeFeedback

    /** A `< 0.08f` micro-stroke was auto-completed from a tap near its start. */
    data class MicroStrokeAutoCompleted(val strokeIndex: Int) : StrokeFeedback

    /** The learner touched a *future* stroke before finishing the current one. */
    data class WrongOrder(
        val expectedStrokeIndex: Int,
        val attemptedStrokeIndex: Int,
    ) : StrokeFeedback

    /** The touch was outside every valid target. */
    data class OffPath(
        val expectedStrokeIndex: Int,
        val expectedPoint: NormalizedPoint,
    ) : StrokeFeedback

    /** Every stroke has been completed. */
    data object SessionComplete : StrokeFeedback
}

/**
 * Swappable stroke-matching contract (spec 09 §3).
 *
 * `CircleDragValidator` is the default hitbox matcher; a freehand vector matcher
 * can replace it for Stage 3 blind mastery without touching the canvas.
 */
interface StrokeValidator {
    val tolerance: Float
    val microStrokeThreshold: Float

    fun createSession(strokes: List<StrokePolyline>): StrokeSession
}
