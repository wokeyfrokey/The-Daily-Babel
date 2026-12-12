package com.dailybabel.shared.domain.srs

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Dual-track SM-2 scheduler with mastery-based scaffolding fade (spec 02 §1).
 *
 * The engine is a pure object: every method returns a new [SrsSchedule] and
 * never mutates the input. Persistence, clock and telemetry live in the data
 * layer / StateHolders.
 *
 * ### Quality mapping
 * | Outcome | `q` |
 * | :--- | :--- |
 * | clean (first try, no hint, no wrong order) | `5` |
 * | hint used (mastery advance blocked) | `3` |
 * | failure or wrong order (lapse) | `2` |
 *
 * ### Mastery escalation
 * `GUIDED -> SEMI_SCAFFOLDED -> BLIND_MASTERY`, each step after
 * [CLEAN_REVIEWS_TO_ADVANCE] consecutive `q == 5` reviews. A `q == 3` hint
 * review resets the streak so a scaffolded solve can never advance the stage.
 */
object DualTrackSm2Engine : SrsScheduler {

    const val CLEAN_REVIEWS_TO_ADVANCE: Int = 2

    private const val CLEAN_QUALITY = 5
    private const val HINT_QUALITY = 3
    private const val LAPSE_QUALITY = 2

    override fun quality(result: SrsReviewResult): Int = when {
        // A lapse always wins, even if the learner later revealed a hint.
        !result.firstTrySuccess || result.wrongOrderCount > 0 -> LAPSE_QUALITY
        result.usedHint -> HINT_QUALITY
        else -> CLEAN_QUALITY
    }

    override fun schedule(
        current: SrsSchedule,
        result: SrsReviewResult,
        nowMillis: Long,
    ): SrsSchedule {
        val q = quality(result)
        val previousEase = current.easeFactor

        var repetitions = current.repetitions
        var intervalDays = current.intervalDays

        if (q < 3) {
            // Lapse: back into short-term relearning.
            repetitions = 0
            intervalDays = 1
        } else {
            intervalDays = when {
                repetitions == 0 -> 1
                repetitions == 1 -> 6
                // SM-2 uses the *previous* ease factor to grow the interval.
                else -> (intervalDays * previousEase).roundToInt()
            }
            repetitions += 1
        }

        val easeFactor = max(
            SrsSchedule.MIN_EASE_FACTOR,
            previousEase + easeDelta(q),
        )

        val mastery = updateMastery(current, q)

        return current.copy(
            masteryStage = mastery.stage,
            consecutiveCleanReviews = mastery.consecutiveCleanReviews,
            easeFactor = easeFactor,
            intervalDays = intervalDays,
            repetitions = repetitions,
            nextDueAtMillis = nowMillis + intervalDays * SrsSchedule.MILLIS_PER_DAY,
        )
    }

    /**
     * SM-2 ease delta: `0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)`.
     *
     * `q = 5 -> +0.10`, `q = 3 -> -0.14`, `q = 2 -> -0.32`.
     */
    internal fun easeDelta(q: Int): Double {
        val miss = 5 - q
        return 0.1 - miss * (0.08 + miss * 0.02)
    }

    private data class MasteryUpdate(
        val stage: MasteryStage,
        val consecutiveCleanReviews: Int,
    )

    private fun updateMastery(current: SrsSchedule, q: Int): MasteryUpdate {
        if (q != CLEAN_QUALITY) {
            return MasteryUpdate(current.masteryStage, consecutiveCleanReviews = 0)
        }
        val streak = current.consecutiveCleanReviews + 1
        return when {
            current.masteryStage == MasteryStage.BLIND_MASTERY ->
                // Already at the top of the fade; keep the streak capped.
                MasteryUpdate(MasteryStage.BLIND_MASTERY, CLEAN_REVIEWS_TO_ADVANCE)
            streak >= CLEAN_REVIEWS_TO_ADVANCE ->
                MasteryUpdate(
                    MasteryStage.fromLevel(current.masteryStage.level + 1),
                    consecutiveCleanReviews = 0,
                )
            else -> MasteryUpdate(current.masteryStage, streak)
        }
    }
}
