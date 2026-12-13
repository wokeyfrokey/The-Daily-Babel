package com.dailybabel.shared.domain.srs

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M3A: Dual-Track SM-2 + mastery escalation.
 */
class DualTrackSm2EngineTest {

    private val engine = DualTrackSm2Engine
    private val now = 1_700_000_000_000L

    private val clean = SrsReviewResult.clean()
    private val hinted = SrsReviewResult(requiredSteps = 1, solvedSteps = 1, usedHint = true)
    private val failed = SrsReviewResult.lapse()

    /** The reading check was skipped: solved evidence never reaches required. */
    private val skipped = SrsReviewResult(requiredSteps = 2, solvedSteps = 1)
    private val wrongOrder =
        SrsReviewResult(requiredSteps = 1, solvedSteps = 1, wrongOrderCount = 1)

    private fun fresh(
        itemType: ItemType = ItemType.LEX,
        id: String = "lex:1",
        repetitions: Int = 0,
        intervalDays: Int = 0,
        easeFactor: Double = 2.5,
        stage: MasteryStage = MasteryStage.GUIDED,
        streak: Int = 0,
    ) = SrsSchedule(
        itemType = itemType,
        itemRefId = id,
        masteryStage = stage,
        consecutiveCleanReviews = streak,
        easeFactor = easeFactor,
        intervalDays = intervalDays,
        repetitions = repetitions,
    )

    // ------------------------------------------------------------------
    // Quality scoring
    // ------------------------------------------------------------------

    @Test
    fun `clean mastery scores q5`() {
        assertEquals(5, engine.quality(clean))
    }

    @Test
    fun `hint usage scores q3`() {
        assertEquals(3, engine.quality(hinted))
    }

    @Test
    fun `first try failure scores q2`() {
        assertEquals(2, engine.quality(failed))
    }

    @Test
    fun `wrong order scores q2 even when first try succeeded`() {
        assertEquals(2, engine.quality(wrongOrder))
    }

    @Test
    fun `wrong order beats a late hint`() {
        val hintedAndWrong = SrsReviewResult(
            requiredSteps = 1,
            solvedSteps = 1,
            usedHint = true,
            wrongOrderCount = 2,
        )
        assertEquals(2, engine.quality(hintedAndWrong))
    }

    @Test
    fun `a skipped required step can never score a clean five`() {
        assertFalse(skipped.firstTrySuccess)
        assertTrue(skipped.skippedRequiredStep)
        assertEquals(2, engine.quality(skipped))
    }

    @Test
    fun `a hint with a skipped step is still a lapse`() {
        val skippedWithHint = SrsReviewResult(
            requiredSteps = 2,
            solvedSteps = 1,
            usedHint = true,
        )
        assertEquals(2, engine.quality(skippedWithHint))
    }

    @Test
    fun `no evidence can never claim first try success`() {
        val evidenceFree = SrsReviewResult(usedHint = false)
        assertFalse(evidenceFree.firstTrySuccess)
        assertEquals(2, engine.quality(evidenceFree))
    }

    @Test
    fun `a mistake always caps the quality at a lapse`() {
        val mistaken = SrsReviewResult(requiredSteps = 1, solvedSteps = 1, mistakes = 1)
        assertFalse(mistaken.firstTrySuccess)
        assertEquals(2, engine.quality(mistaken))
    }

    // ------------------------------------------------------------------
    // SM-2 interval growth
    // ------------------------------------------------------------------

    @Test
    fun `first clean review schedules one day and raises ease`() {
        val next = engine.schedule(fresh(), clean, now)
        assertEquals(1, next.intervalDays)
        assertEquals(1, next.repetitions)
        assertEquals(2.6, next.easeFactor, 1e-9)
        assertEquals(now + SrsSchedule.MILLIS_PER_DAY, next.nextDueAtMillis)
    }

    @Test
    fun `clean reviews grow the interval 1 then 6 then round 6 times ease`() {
        var schedule = fresh()
        val intervals = mutableListOf<Int>()
        repeat(3) {
            schedule = engine.schedule(schedule, clean, now)
            intervals += schedule.intervalDays
        }
        assertEquals(listOf(1, 6, 16), intervals)
        assertEquals(3, schedule.repetitions)
        assertEquals(2.8, schedule.easeFactor, 1e-9)
    }

    @Test
    fun `hint review grows slowly and lowers ease`() {
        val next = engine.schedule(fresh(), hinted, now)
        assertEquals(3, engine.quality(hinted))
        assertEquals(1, next.intervalDays)
        assertEquals(1, next.repetitions)
        assertEquals(2.36, next.easeFactor, 1e-9)
    }

    @Test
    fun `lapse resets repetitions and interval and drops ease`() {
        val matured = fresh(repetitions = 3, intervalDays = 30, easeFactor = 2.7)
        val next = engine.schedule(matured, failed, now)
        assertEquals(0, next.repetitions)
        assertEquals(1, next.intervalDays)
        assertEquals(2.38, next.easeFactor, 1e-9)
    }

    @Test
    fun `post lapse relearning climbs 1 then 6 again`() {
        var schedule = engine.schedule(fresh(repetitions = 3, intervalDays = 30), failed, now)
        assertEquals(1, schedule.intervalDays)
        assertEquals(0, schedule.repetitions)

        schedule = engine.schedule(schedule, clean, now)
        assertEquals(1, schedule.intervalDays)
        assertEquals(1, schedule.repetitions)

        schedule = engine.schedule(schedule, clean, now)
        assertEquals(6, schedule.intervalDays)
        assertEquals(2, schedule.repetitions)
    }

    @Test
    fun `ease factor never drops below the floor`() {
        val fragile = fresh(easeFactor = 1.35)
        val next = engine.schedule(fragile, wrongOrder, now)
        assertEquals(SrsSchedule.MIN_EASE_FACTOR, next.easeFactor, 1e-9)
    }

    @Test
    fun `ease delta matches the SM-2 formula`() {
        assertEquals(0.1, DualTrackSm2Engine.easeDelta(5), 1e-9)
        assertEquals(-0.14, DualTrackSm2Engine.easeDelta(3), 1e-9)
        assertEquals(-0.32, DualTrackSm2Engine.easeDelta(2), 1e-9)
    }

    // ------------------------------------------------------------------
    // Mastery escalation
    // ------------------------------------------------------------------

    @Test
    fun `two clean reviews advance stage 1 to stage 2`() {
        var schedule = fresh()
        schedule = engine.schedule(schedule, clean, now)
        assertEquals(MasteryStage.GUIDED, schedule.masteryStage)
        assertEquals(1, schedule.consecutiveCleanReviews)

        schedule = engine.schedule(schedule, clean, now)
        assertEquals(MasteryStage.SEMI_SCAFFOLDED, schedule.masteryStage)
        assertEquals(0, schedule.consecutiveCleanReviews)
    }

    @Test
    fun `two further clean reviews advance stage 2 to stage 3`() {
        var schedule = fresh(stage = MasteryStage.SEMI_SCAFFOLDED)
        schedule = engine.schedule(schedule, clean, now)
        assertEquals(MasteryStage.SEMI_SCAFFOLDED, schedule.masteryStage)
        schedule = engine.schedule(schedule, clean, now)
        assertEquals(MasteryStage.BLIND_MASTERY, schedule.masteryStage)
    }

    @Test
    fun `blind mastery never escalates beyond stage 3`() {
        var schedule = fresh(stage = MasteryStage.BLIND_MASTERY)
        repeat(4) { schedule = engine.schedule(schedule, clean, now) }
        assertEquals(MasteryStage.BLIND_MASTERY, schedule.masteryStage)
    }

    @Test
    fun `hint blocks mastery advancement and resets the clean streak`() {
        val nearlyAdvanced = fresh(streak = 1)
        val next = engine.schedule(nearlyAdvanced, hinted, now)
        assertEquals(MasteryStage.GUIDED, next.masteryStage)
        assertEquals(0, next.consecutiveCleanReviews)
    }

    @Test
    fun `a lapse resets the clean streak`() {
        val nearlyAdvanced = fresh(streak = 1)
        val next = engine.schedule(nearlyAdvanced, failed, now)
        assertEquals(MasteryStage.GUIDED, next.masteryStage)
        assertEquals(0, next.consecutiveCleanReviews)
    }

    // ------------------------------------------------------------------
    // Dual-track isolation
    // ------------------------------------------------------------------

    @Test
    fun `missing a word never creates or touches a grammar schedule`() {
        val deck = DualTrackDeck().review(ItemType.LEX, "lex:1", failed, now)
        assertEquals(1, deck.wordItems.size)
        assertTrue(deck.grammarItems.isEmpty())
        assertNull(
            deck.scheduleFor(ItemType.GRAMMAR, "lex:1"),
            "A word lapse must not leak into the grammar track.",
        )
    }

    @Test
    fun `missing grammar never penalises a known word`() {
        val grammarKey = SrsItemKey(ItemType.GRAMMAR, "N5-GRAM-001")
        val seeded = DualTrackDeck(
            wordItems = mapOf(
                SrsItemKey(ItemType.LEX, "lex:1") to fresh(
                    itemType = ItemType.LEX,
                    id = "lex:1",
                    repetitions = 2,
                    intervalDays = 6,
                    easeFactor = 2.7,
                ),
            ),
            grammarItems = mapOf(grammarKey to fresh(itemType = ItemType.GRAMMAR, id = "N5-GRAM-001")),
        )

        val afterGrammarMiss = seeded.review(
            ItemType.GRAMMAR,
            "N5-GRAM-001",
            failed,
            now,
        )

        assertEquals(
            seeded.wordItems,
            afterGrammarMiss.wordItems,
            "Grammar review must leave word schedules byte-identical.",
        )
        assertEquals(
            0,
            afterGrammarMiss.grammarItems.getValue(grammarKey).repetitions,
            "The failed grammar socket resets its own repetitions.",
        )
    }

    @Test
    fun `word and grammar tracks hold independent schedules for the same id`() {
        val deck = DualTrackDeck()
            .review(ItemType.KANJI, "食", clean, now)
            .review(ItemType.GRAMMAR, "食", failed, now)

        val word = deck.scheduleFor(ItemType.KANJI, "食")
        val grammar = deck.scheduleFor(ItemType.GRAMMAR, "食")

        assertEquals(1, word?.repetitions)
        assertEquals(0, grammar?.repetitions)
    }

    @Test
    fun `due queue filters by time and sorts earliest first`() {
        val overdue = fresh(id = "a").copy(nextDueAtMillis = now - 10_000)
        val dueNow = fresh(id = "b").copy(nextDueAtMillis = now)
        val future = fresh(id = "c").copy(nextDueAtMillis = now + 10_000)

        val due = engine.dueSchedules(listOf(future, dueNow, overdue), now)
        assertEquals(listOf("a", "b"), due.map { it.itemRefId })
        assertFalse(engine.isDue(future, now))
        assertTrue(engine.isDue(dueNow, now))
    }

    @Test
    fun `deck due items span both tracks`() {
        val deck = DualTrackDeck()
            .review(ItemType.LEX, "lex:1", failed, now)
            .review(ItemType.GRAMMAR, "g:1", failed, now)
        val due = deck.dueItems(now + 2 * SrsSchedule.MILLIS_PER_DAY)
        assertEquals(2, due.size)
    }
}
