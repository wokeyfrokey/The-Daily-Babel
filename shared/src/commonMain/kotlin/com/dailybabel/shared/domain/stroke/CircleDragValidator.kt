package com.dailybabel.shared.domain.stroke

import com.dailybabel.shared.domain.srs.MasteryStage
import com.dailybabel.shared.domain.srs.SrsReviewResult

/**
 * Thumb-friendly circle-drag stroke matcher (spec 02 §3).
 *
 * Design goals:
 *  * **Forgiving hitbox** — a touch is accepted when it lands within
 *    [tolerance] (`0.14f` normalized) of any pending point in the active
 *    stroke, so a fast thumb never has to hit an exact sample.
 *  * **Micro-stroke auto-complete** — strokes shorter than
 *    [microStrokeThreshold] (`0.08f`) complete on a tap near their start point
 *    (e.g. the dot in `い`).
 *  * **Wrong-order guard** — touching the start of a *future* stroke increments
 *    [StrokeSession.wrongOrderCount] and feeds the SM-2 penalty.
 */
class CircleDragValidator(
    override val tolerance: Float = DEFAULT_TOLERANCE,
    override val microStrokeThreshold: Float = MICRO_STROKE_THRESHOLD,
) : StrokeValidator {

    init {
        require(tolerance > 0f) { "tolerance must be > 0" }
        require(microStrokeThreshold >= 0f) { "microStrokeThreshold must be >= 0" }
    }

    override fun createSession(strokes: List<StrokePolyline>): StrokeSession {
        require(strokes.isNotEmpty()) { "A stroke session needs at least one stroke." }
        return StrokeSession(strokes, tolerance, microStrokeThreshold)
    }

    companion object {
        const val DEFAULT_TOLERANCE: Float = 0.14f
        const val MICRO_STROKE_THRESHOLD: Float = 0.08f
    }
}

/**
 * Mutable per-character drawing session.
 *
 * The session is intentionally *not* thread-safe: it is owned by one canvas
 * gesture stream on the main dispatcher.
 */
class StrokeSession internal constructor(
    val strokes: List<StrokePolyline>,
    val tolerance: Float,
    val microStrokeThreshold: Float,
) {
    /** Index of the stroke currently being drawn; equals [strokes].size when done. */
    var currentStrokeIndex: Int = 0
        private set

    /** Index of the next point the learner must reach inside the active stroke. */
    var progressIndex: Int = 0
        private set

    /** Wrong-order attempts; forwarded to `DualTrackSm2Engine` as a `q = 2` lapse. */
    var wrongOrderCount: Int = 0
        private set

    /** Touches that landed outside every valid hitbox. */
    var offPathCount: Int = 0
        private set

    /** Highest stroke index reached so far, used for the progress bar. */
    var highestCompletedStroke: Int = -1
        private set

    val totalStrokes: Int
        get() = strokes.size

    val isComplete: Boolean
        get() = currentStrokeIndex >= strokes.size

    val completionRatio: Float
        get() = when {
            strokes.isEmpty() -> 0f
            isComplete -> 1f
            else -> (currentStrokeIndex + progressFraction()).toFloat() / totalStrokes
        }

    /** Visual fade for the current mastery stage (Stage 1 -> 3). */
    fun visualMode(stage: MasteryStage): MasteryVisualMode = stage.visualMode()

    /**
     * Route one touch / drag sample.
     *
     * @return the [StrokeFeedback] that the canvas should animate.
     */
    fun onTouch(point: NormalizedPoint): StrokeFeedback {
        if (isComplete) return StrokeFeedback.SessionComplete

        val strokeIndex = currentStrokeIndex
        val stroke = strokes[strokeIndex]

        // 1. Micro-stroke auto-complete on a tap near the start point.
        if (stroke.length < microStrokeThreshold &&
            point.distanceTo(stroke.start) <= tolerance
        ) {
            highestCompletedStroke = strokeIndex
            advanceStroke()
            return if (isComplete) {
                StrokeFeedback.SessionComplete
            } else {
                StrokeFeedback.MicroStrokeAutoCompleted(strokeIndex)
            }
        }

        // 2. Accept the furthest pending point inside the hitbox.
        val furthest = furthestReachableIndex(stroke, point)
        if (furthest != null) {
            progressIndex = furthest + 1
            if (progressIndex >= stroke.points.size) {
                highestCompletedStroke = strokeIndex
                advanceStroke()
                return if (isComplete) {
                    StrokeFeedback.SessionComplete
                } else {
                    StrokeFeedback.StrokeCompleted(strokeIndex)
                }
            }
            return StrokeFeedback.PointAccepted(strokeIndex, furthest)
        }

        // 3. Wrong order: the learner jumped to a later stroke's start.
        for (future in strokeIndex + 1 until strokes.size) {
            if (point.distanceTo(strokes[future].start) <= tolerance) {
                wrongOrderCount += 1
                return StrokeFeedback.WrongOrder(
                    expectedStrokeIndex = strokeIndex,
                    attemptedStrokeIndex = future,
                )
            }
        }

        // 4. Off path.
        offPathCount += 1
        return StrokeFeedback.OffPath(
            expectedStrokeIndex = strokeIndex,
            expectedPoint = stroke.points.getOrElse(progressIndex) { stroke.end },
        )
    }

    /** True when the stroke start has been engaged (or the stroke auto-completed). */
    fun isStartEngaged(): Boolean = currentStrokeIndex > 0

    /** Review outcome for the SM-2 engine, including the wrong-order penalty. */
    fun toReviewResult(usedHint: Boolean = false): SrsReviewResult {
        val clean = wrongOrderCount == 0 && offPathCount == 0
        return SrsReviewResult(
            requiredSteps = 1,
            solvedSteps = if (clean) 1 else 0,
            mistakes = wrongOrderCount + offPathCount,
            usedHint = usedHint,
            wrongOrderCount = wrongOrderCount,
        )
    }

    private fun advanceStroke() {
        currentStrokeIndex += 1
        progressIndex = 0
    }

    private fun furthestReachableIndex(stroke: StrokePolyline, point: NormalizedPoint): Int? {
        var found: Int? = null
        for (index in progressIndex until stroke.points.size) {
            if (point.distanceTo(stroke.points[index]) <= tolerance) found = index
        }
        return found
    }

    private fun progressFraction(): Float {
        if (isComplete) return 0f
        val stroke = strokes[currentStrokeIndex]
        if (stroke.points.size <= 1) {
            return if (progressIndex > 0) 1f else 0f
        }
        return (progressIndex.toFloat() / (stroke.points.size - 1)).coerceIn(0f, 1f)
    }
}

/** Distance helper kept for tests and UI glow effects. */
internal fun NormalizedPoint.isWithinTolerance(other: NormalizedPoint, tolerance: Float): Boolean =
    distanceTo(other) <= tolerance
