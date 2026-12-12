package com.dailybabel.shared.domain.telemetry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Spec 10 §2.2: non-punitive Reader Grading tiers. */
class EditionGradingSummaryTest {

    @Test
    fun `clean run with no hints earns the front page`() {
        assertEquals(
            ReaderVerdictTier.FRONT_PAGE_HIT,
            EditionGradingSummary.verdictFor(totalBlocks = 6, firstTryCleanCount = 6, hintCount = 0),
        )
    }

    @Test
    fun `a hint on a clean run drops to a solid press run`() {
        assertEquals(
            ReaderVerdictTier.SOLID_PRINT,
            EditionGradingSummary.verdictFor(totalBlocks = 6, firstTryCleanCount = 6, hintCount = 1),
        )
    }

    @Test
    fun `low accuracy is a rough draft with an RIP suggestion`() {
        val summary = EditionGradingSummary.of(
            editionId = 3L,
            totalBlocks = 6,
            firstTryCleanCount = 1,
            hintAssistedCount = 2,
            mistakeBreakdowns = listOf(
                ErrorCategoryBreakdown("hiraganization", 3, listOf("kanji:休")),
            ),
            dueRipKanjiCount = 1,
        )
        assertEquals(ReaderVerdictTier.NEEDS_SECOND_PASS, summary.readerVerdictTier)
        assertTrue(summary.suggestsRipReview)
    }

    @Test
    fun `summary counters are clamped to the block count`() {
        val summary = EditionGradingSummary.of(
            editionId = 4L,
            totalBlocks = 3,
            firstTryCleanCount = 9,
            hintAssistedCount = 2,
            mistakeBreakdowns = emptyList(),
            dueRipKanjiCount = 0,
        )
        assertEquals(3, summary.firstTryCleanCount)
        assertEquals(1.0, summary.firstTryAccuracy)
    }
}
