package com.dailybabel.shared.domain.model

/**
 * Per-JLPT-tier progress shown on Home (M7).
 *
 * `isBenchmarkPassed` is the *placement* signal: not one more mastery gate, but
 * the only thing that unlocks a harder tier. Edition distribution stays
 * independent of perfect SRS mastery, so a learner can finish (and publish)
 * every edition of an unlocked tier without owning a single SM-2 row.
 */
data class TierProgressSummary(
    val jlptLevel: String,
    val completedEditions: Int = 0,
    val totalEditions: Int = 0,
    val isBenchmarkPassed: Boolean = false,
) {
    val progressPercent: Int
        get() = if (totalEditions <= 0) {
            0
        } else {
            ((completedEditions.toFloat() / totalEditions) * 100f).toInt().coerceIn(0, 100)
        }

    val isComplete: Boolean
        get() = totalEditions > 0 && completedEditions >= totalEditions
}
