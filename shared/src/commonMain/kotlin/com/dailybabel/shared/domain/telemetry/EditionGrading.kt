package com.dailybabel.shared.domain.telemetry

/**
 * Non-punitive Reader Grading tiers (spec 10 §2.2).
 *
 * Copy is fixed by the spec so every edition ends on the same calm, diegetic
 * notes. There is deliberately no "fail" state.
 */
enum class ReaderVerdictTier(
    /** Diegetic Japanese verdict copy (default chrome). */
    val headlineJa: String,
    val editorNoteJa: String,
    /** Spec 10 §2.2 English copy, surfaced only through the `?` drawer. */
    val headline: String,
    val editorNote: String,
) {
    FRONT_PAGE_HIT(
        headlineJa = "ていねいな刷り上がり。読者はするすると読みすすめた。",
        editorNoteJa = "どの席もきれいに校了。次の号はもう刷り場に出ている。",
        headline = "Clean print—readers flew through this issue.",
        editorNote = "Every desk held together cleanly. " +
            "Next edition is ready on the rack.",
    ),
    SOLID_PRINT(
        headlineJa = "順調な部数。インクのかすれがいくつか残った。",
        editorNoteJa = "ほとんどの欄は無事に刷れた。明日の号を組む前に、下の赤字メモをひととおり確かめておこう。",
        headline = "Good circulation—a few ink smudges along the way.",
        editorNote = "Most columns landed smoothly. Check the flagged notes " +
            "below before tomorrow's issue.",
    ),
    NEEDS_SECOND_PASS(
        headlineJa = "読み手がいくつかの行で手を止めた。",
        editorNoteJa = "急がなくていい。見つけた誤りはぜんぶ THE RIP に並べた。次にながめる時、きっと定着する。",
        headline = "Readers paused on a few tricky lines.",
        editorNote = "No rush—every slip is already queued in THE RIP " +
            "so it sticks next time.",
    ),
}

/** One `player_mistake_logs.error_category` group inside an edition. */
data class ErrorCategoryBreakdown(
    val category: String,
    val mistakeCount: Int,
    val sampleItemRefIds: List<String> = emptyList(),
)

/** Session-scoped grading recap for one edition (spec 02 §5). */
data class EditionGradingSummary(
    val editionId: Long,
    val totalBlocks: Int,
    val firstTryCleanCount: Int,
    val hintAssistedCount: Int,
    val readerVerdictTier: ReaderVerdictTier,
    val mistakeBreakdowns: List<ErrorCategoryBreakdown> = emptyList(),
    val dueRipKanjiCount: Int = 0,
) {
    /** First-try accuracy across logged blocks (1.0 when nothing was logged yet). */
    val firstTryAccuracy: Double
        get() = if (totalBlocks == 0) 0.0 else firstTryCleanCount.toDouble() / totalBlocks

    /** True when a THE RIP deep-link is warranted by the mistake mix. */
    val suggestsRipReview: Boolean
        get() = dueRipKanjiCount > 0 ||
            mistakeBreakdowns.any { it.category == "hiraganization" || it.category == "stroke_order" }

    companion object {
        /** Canonical error categories the UI groups by (spec 10 §2.3). */
        val CATEGORIES: List<String> = listOf(
            "hiraganization",
            "stroke_order",
            "attachment",
            "register",
        )

        /**
         * Compute the verdict band from edition-scoped counters.
         *
         * @param totalBlocks persisted block count for the edition.
         * @param firstTryCleanCount blocks solved on the first attempt.
         * @param hintCount blocks that required a Kanji Hint Toggle reveal.
         */
        fun verdictFor(
            totalBlocks: Int,
            firstTryCleanCount: Int,
            hintCount: Int,
        ): ReaderVerdictTier {
            if (totalBlocks <= 0) return ReaderVerdictTier.NEEDS_SECOND_PASS
            val accuracy = firstTryCleanCount.toDouble() / totalBlocks
            return when {
                accuracy >= 0.85 && hintCount == 0 -> ReaderVerdictTier.FRONT_PAGE_HIT
                accuracy >= 0.65 -> ReaderVerdictTier.SOLID_PRINT
                else -> ReaderVerdictTier.NEEDS_SECOND_PASS
            }
        }

        /** Build a summary, deriving the verdict from the counters. */
        fun of(
            editionId: Long,
            totalBlocks: Int,
            firstTryCleanCount: Int,
            hintAssistedCount: Int,
            mistakeBreakdowns: List<ErrorCategoryBreakdown>,
            dueRipKanjiCount: Int,
        ): EditionGradingSummary = EditionGradingSummary(
            editionId = editionId,
            totalBlocks = totalBlocks,
            firstTryCleanCount = firstTryCleanCount.coerceIn(0, totalBlocks),
            hintAssistedCount = hintAssistedCount.coerceAtLeast(0),
            readerVerdictTier = verdictFor(totalBlocks, firstTryCleanCount, hintAssistedCount),
            mistakeBreakdowns = mistakeBreakdowns,
            dueRipKanjiCount = dueRipKanjiCount.coerceAtLeast(0),
        )
    }
}
