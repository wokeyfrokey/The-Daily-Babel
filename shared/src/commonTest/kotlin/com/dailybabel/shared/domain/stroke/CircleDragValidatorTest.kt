package com.dailybabel.shared.domain.stroke

import com.dailybabel.shared.domain.srs.MasteryStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * M3A: Circle-Drag hitbox tolerance, micro-strokes and wrong-order penalties.
 */
class CircleDragValidatorTest {

    private val validator = CircleDragValidator()

    private fun stroke(vararg points: Pair<Float, Float>): StrokePolyline =
        StrokePolyline(points.map { NormalizedPoint(it.first, it.second) })

    private fun point(x: Float, y: Float) = NormalizedPoint(x, y)

    @Test
    fun `tolerance and micro stroke thresholds match the spec`() {
        assertEquals(0.14f, validator.tolerance)
        assertEquals(0.08f, validator.microStrokeThreshold)
    }

    @Test
    fun `touch within tolerance advances the progress pointer`() {
        val session = validator.createSession(listOf(stroke(0.1f to 0.1f, 0.5f to 0.1f)))
        val feedback = session.onTouch(point(0.12f, 0.1f))
        val accepted = assertIs<StrokeFeedback.PointAccepted>(feedback)
        assertEquals(0, accepted.strokeIndex)
        assertEquals(0, accepted.pointIndex)
        assertEquals(1, session.progressIndex)
    }

    @Test
    fun `touch outside the hitbox is off path`() {
        val session = validator.createSession(listOf(stroke(0.1f to 0.1f, 0.5f to 0.1f)))
        val feedback = session.onTouch(point(0.9f, 0.9f))
        assertIs<StrokeFeedback.OffPath>(feedback)
        assertEquals(1, session.offPathCount)
        assertFalse(session.isComplete)
    }

    @Test
    fun `dragging to a future stroke start is a wrong order penalty`() {
        val session = validator.createSession(
            listOf(
                stroke(0.1f to 0.1f, 0.5f to 0.1f),
                stroke(0.1f to 0.5f, 0.5f to 0.5f),
            ),
        )
        val feedback = session.onTouch(point(0.11f, 0.5f))
        val wrongOrder = assertIs<StrokeFeedback.WrongOrder>(feedback)
        assertEquals(0, wrongOrder.expectedStrokeIndex)
        assertEquals(1, wrongOrder.attemptedStrokeIndex)
        assertEquals(1, session.wrongOrderCount)
    }

    @Test
    fun `micro stroke auto completes on a tap near its start`() {
        val session = validator.createSession(
            listOf(
                stroke(0.1f to 0.1f, 0.15f to 0.1f),
                stroke(0.5f to 0.5f, 0.7f to 0.5f),
            ),
        )
        val feedback = session.onTouch(point(0.11f, 0.1f))
        assertIs<StrokeFeedback.MicroStrokeAutoCompleted>(feedback)
        assertEquals(1, session.currentStrokeIndex)
    }

    @Test
    fun `completing the last stroke finishes the session`() {
        val session = validator.createSession(listOf(stroke(0.1f to 0.1f, 0.5f to 0.1f)))
        session.onTouch(point(0.1f, 0.1f))
        val feedback = session.onTouch(point(0.5f, 0.1f))
        assertIs<StrokeFeedback.SessionComplete>(feedback)
        assertTrue(session.isComplete)
        assertEquals(1f, session.completionRatio)
    }

    @Test
    fun `wrong order produces a failing review result`() {
        val session = validator.createSession(
            listOf(
                stroke(0.1f to 0.1f, 0.5f to 0.1f),
                stroke(0.1f to 0.5f, 0.5f to 0.5f),
            ),
        )
        session.onTouch(point(0.11f, 0.5f))
        val result = session.toReviewResult(usedHint = false)
        assertFalse(result.firstTrySuccess)
        assertEquals(1, result.wrongOrderCount)
        assertEquals(2, com.dailybabel.shared.domain.srs.DualTrackSm2Engine.quality(result))
    }

    @Test
    fun `clean completion produces a clean review result`() {
        val session = validator.createSession(listOf(stroke(0.1f to 0.1f, 0.5f to 0.1f)))
        session.onTouch(point(0.1f, 0.1f))
        session.onTouch(point(0.5f, 0.1f))
        val result = session.toReviewResult()
        assertTrue(result.isClean)
    }

    @Test
    fun `mastery stage maps to a visual fade mode`() {
        val session = validator.createSession(listOf(stroke(0.1f to 0.1f, 0.5f to 0.1f)))
        assertEquals(MasteryVisualMode.FULL_GHOST_PATH, session.visualMode(MasteryStage.GUIDED))
        assertEquals(MasteryVisualMode.NUMBERED_START_CIRCLE, session.visualMode(MasteryStage.SEMI_SCAFFOLDED))
        assertEquals(MasteryVisualMode.BLANK_GRID, session.visualMode(MasteryStage.BLIND_MASTERY))
    }
}
