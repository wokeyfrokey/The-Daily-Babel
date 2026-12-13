package com.dailybabel.shared.domain.srs

/**
 * SRS item taxonomy (spec 02 §1).
 *
 * `HANZI` is intentionally absent: the frozen M1 schema stores Chinese hanzi
 * under `item_type = 'hanzi'` but the M0/M1 contract enumerates four types.
 * [fromDatabaseKey] folds `hanzi` onto [KANJI] so the script-character track
 * keeps working without widening the frozen contract.
 */
enum class ItemType {
    KANA,
    KANJI,
    LEX,
    GRAMMAR;

    /** Word/Kanji track vs. Grammar track — the heart of dual-track isolation. */
    val track: SrsTrack
        get() = when (this) {
            KANA, KANJI, LEX -> SrsTrack.WORD
            GRAMMAR -> SrsTrack.GRAMMAR
        }

    /** Value stored in `player_srs_state.item_type`. */
    val databaseKey: String
        get() = when (this) {
            KANA -> "kana"
            KANJI -> "kanji"
            LEX -> "lex"
            GRAMMAR -> "grammar"
        }

    companion object {
        fun fromDatabaseKey(key: String): ItemType? = when (key.trim().lowercase()) {
            "kana" -> KANA
            "kanji", "hanzi" -> KANJI
            "lex", "lexical", "word" -> LEX
            "grammar" -> GRAMMAR
            else -> null
        }
    }
}

/** The two independent SM-2 tracks. Reviews never bleed across tracks. */
enum class SrsTrack { WORD, GRAMMAR }

/**
 * Mastery-based scaffolding fade (spec 02 §1, spec 03 §3 Loop 2 Tab A).
 *
 * Persisted in `player_srs_state` (1, 2 or 3). The physical column name was
 * frozen by the M1 schema contract; in code this is the mastery stage.
 */
enum class MasteryStage(val level: Int) {
    GUIDED(1),
    SEMI_SCAFFOLDED(2),
    BLIND_MASTERY(3);

    companion object {
        fun fromLevel(level: Int): MasteryStage = when {
            level <= 1 -> GUIDED
            level == 2 -> SEMI_SCAFFOLDED
            else -> BLIND_MASTERY
        }
    }
}

/**
 * Evidence-backed outcome of a single review interaction (stroke draw, headline
 * socket, red-pen repair, reading + meaning).
 *
 * The caller must report **what actually happened**, never a pre-digested
 * "first try success" bit: a review can only claim a clean first try when it
 * proves every required step was solved with no mistake. A missing `requiredSteps`
 * (the default) therefore can never score `q = 5`, which is what stops a UI that
 * skips the reading check or opens the hint drawer from fabricating mastery.
 *
 * @param requiredSteps steps this exercise requires for a complete solve
 *   (`0` means the caller supplied no evidence and no clean credit is possible).
 * @param solvedSteps steps the learner actually solved; a skipped step is not
 *   counted, so `solvedSteps < requiredSteps` is a skip.
 * @param mistakes wrong answers made before the final solve.
 * @param usedHint the learner revealed a scaffold (reading, ghost path, English
 *   drawer, faded-ruby toggle, ...).
 * @param wrongOrderCount wrong-order stroke attempts or out-of-sequence sockets.
 */
data class SrsReviewResult(
    val requiredSteps: Int = 0,
    val solvedSteps: Int = 0,
    val mistakes: Int = 0,
    val usedHint: Boolean = false,
    val wrongOrderCount: Int = 0,
) {
    init {
        require(requiredSteps >= 0) { "requiredSteps must be >= 0, was $requiredSteps" }
        require(solvedSteps in 0..requiredSteps) {
            "solvedSteps must be within 0..$requiredSteps, was $solvedSteps"
        }
        require(mistakes >= 0) { "mistakes must be >= 0, was $mistakes" }
        require(wrongOrderCount >= 0) { "wrongOrderCount must be >= 0, was $wrongOrderCount" }
    }

    /**
     * Derived, not supplied: every required step solved with no mistake and no
     * wrong-order penalty. Hints do not clear correctness, they only cap quality.
     */
    val firstTrySuccess: Boolean
        get() = requiredSteps > 0 &&
            solvedSteps >= requiredSteps &&
            mistakes == 0 &&
            wrongOrderCount == 0

    /** True when at least one required step was never solved (skipped). */
    val skippedRequiredStep: Boolean
        get() = solvedSteps < requiredSteps

    /** Clean mastery: no failure, no hint, no wrong-order penalty. */
    val isClean: Boolean
        get() = firstTrySuccess && !usedHint && wrongOrderCount == 0

    companion object {
        /** Every step solved on the first attempt, without a scaffold. */
        fun clean(requiredSteps: Int = 1): SrsReviewResult =
            SrsReviewResult(requiredSteps = requiredSteps, solvedSteps = requiredSteps)

        /** A failed/abandoned attempt that must score a lapse (`q <= 2`). */
        fun lapse(
            requiredSteps: Int = 1,
            solvedSteps: Int = 0,
            usedHint: Boolean = false,
            wrongOrderCount: Int = 0,
        ): SrsReviewResult = SrsReviewResult(
            requiredSteps = requiredSteps,
            solvedSteps = solvedSteps.coerceIn(0, requiredSteps),
            mistakes = 1,
            usedHint = usedHint,
            wrongOrderCount = wrongOrderCount,
        )
    }
}

/**
 * Complete SM-2 + mastery row, mirroring one `player_srs_state` record.
 *
 * @param nextDueAtMillis epoch millis (`next_due_at`).
 */
data class SrsSchedule(
    val itemType: ItemType,
    val itemRefId: String,
    val languageCode: String = "ja",
    val masteryStage: MasteryStage = MasteryStage.GUIDED,
    val consecutiveCleanReviews: Int = 0,
    val easeFactor: Double = INITIAL_EASE_FACTOR,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val nextDueAtMillis: Long = 0L,
) {
    val track: SrsTrack
        get() = itemType.track

    init {
        require(easeFactor >= 1.0) { "easeFactor must be >= 1.0, was $easeFactor" }
        require(intervalDays >= 0) { "intervalDays must be >= 0, was $intervalDays" }
        require(repetitions >= 0) { "repetitions must be >= 0, was $repetitions" }
    }

    companion object {
        const val INITIAL_EASE_FACTOR: Double = 2.5
        const val MIN_EASE_FACTOR: Double = 1.3
        const val MILLIS_PER_DAY: Long = 24L * 60L * 60L * 1000L
    }
}

/** Stable identity of an item inside one track. */
data class SrsItemKey(
    val itemType: ItemType,
    val itemRefId: String,
)

/**
 * Swappable scheduling contract (spec 09 §3).
 *
 * `DualTrackSm2Engine` is the default binding; an FSRS implementation can be
 * dropped in later without touching a single StateHolder.
 */
interface SrsScheduler {
    /** Map a review outcome onto the SM-2 quality score `0..5`. */
    fun quality(result: SrsReviewResult): Int

    /** Produce the next persisted schedule after a review. Pure function. */
    fun schedule(current: SrsSchedule, result: SrsReviewResult, nowMillis: Long): SrsSchedule

    /** True when the item is due at [nowMillis]. */
    fun isDue(schedule: SrsSchedule, nowMillis: Long): Boolean =
        nowMillis >= schedule.nextDueAtMillis

    /** Due items, earliest first, optionally limited. */
    fun dueSchedules(
        schedules: List<SrsSchedule>,
        nowMillis: Long,
        limit: Int = Int.MAX_VALUE,
    ): List<SrsSchedule> = schedules
        .asSequence()
        .filter { isDue(it, nowMillis) }
        .sortedBy { it.nextDueAtMillis }
        .take(limit)
        .toList()
}

/**
 * Immutable dual-track deck. Word/Kanji reviews touch only [wordItems];
 * grammar socket / red-pen reviews touch only [grammarItems]. There is no code
 * path that mutates both maps in one review, which is what guarantees the spec
 * rule "never penalizing known words in the same sentence".
 */
data class DualTrackDeck(
    val wordItems: Map<SrsItemKey, SrsSchedule> = emptyMap(),
    val grammarItems: Map<SrsItemKey, SrsSchedule> = emptyMap(),
) {
    fun scheduleFor(itemType: ItemType, itemRefId: String): SrsSchedule? =
        itemsFor(itemType.track)[SrsItemKey(itemType, itemRefId)]

    fun itemsFor(track: SrsTrack): Map<SrsItemKey, SrsSchedule> = when (track) {
        SrsTrack.WORD -> wordItems
        SrsTrack.GRAMMAR -> grammarItems
    }

    fun allItems(): List<SrsSchedule> = wordItems.values.toList() + grammarItems.values

    fun dueItems(
        nowMillis: Long,
        scheduler: SrsScheduler = DualTrackSm2Engine,
        limit: Int = Int.MAX_VALUE,
    ): List<SrsSchedule> = scheduler.dueSchedules(allItems(), nowMillis, limit)

    /**
     * Apply one review to a single item on the correct track.
     *
     * Items that were never introduced start from a fresh [SrsSchedule].
     */
    fun review(
        itemType: ItemType,
        itemRefId: String,
        result: SrsReviewResult,
        nowMillis: Long,
        languageCode: String = "ja",
        scheduler: SrsScheduler = DualTrackSm2Engine,
    ): DualTrackDeck {
        val key = SrsItemKey(itemType, itemRefId)
        val current = scheduleFor(itemType, itemRefId)
            ?: SrsSchedule(
                itemType = itemType,
                itemRefId = itemRefId,
                languageCode = languageCode,
            )
        val next = scheduler.schedule(current, result, nowMillis)
        return when (itemType.track) {
            SrsTrack.WORD -> copy(wordItems = wordItems + (key to next))
            SrsTrack.GRAMMAR -> copy(grammarItems = grammarItems + (key to next))
        }
    }

    companion object {
        fun from(schedules: Iterable<SrsSchedule>): DualTrackDeck {
            var deck = DualTrackDeck()
            for (schedule in schedules) {
                val key = SrsItemKey(schedule.itemType, schedule.itemRefId)
                deck = when (schedule.itemType.track) {
                    SrsTrack.WORD -> deck.copy(wordItems = deck.wordItems + (key to schedule))
                    SrsTrack.GRAMMAR -> deck.copy(grammarItems = deck.grammarItems + (key to schedule))
                }
            }
            return deck
        }
    }
}
