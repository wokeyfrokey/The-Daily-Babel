package com.dailybabel.shared.presentation.therip

import com.dailybabel.shared.data.LexicalCatalogStore
import com.dailybabel.shared.data.ScriptCatalogStore
import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.data.model.LexicalItemSummary
import com.dailybabel.shared.domain.srs.DualTrackSm2Engine
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.MasteryStage
import com.dailybabel.shared.domain.srs.SrsReviewResult
import com.dailybabel.shared.domain.srs.SrsSchedule
import com.dailybabel.shared.domain.srs.SrsScheduler
import com.dailybabel.shared.domain.stroke.SvgPathSampler
import com.dailybabel.shared.presentation.base.BaseStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.datetime.Clock

/**
 * Loop 2 StateHolder: THE RIP (Stroke Drawer + Contextual Hiraganization).
 *
 * [openItem] is the deep-link entry point used by the newspaper when a kanji is
 * missed (`itemId: String`, e.g. `kanji:食`). The resolved item is shown in the
 * Stroke Drawer and survives mode/tab toggles.
 */
class TheRipStateHolder(
    private val srsQueue: SrsQueueStore,
    private val catalog: ScriptCatalogStore? = null,
    /**
     * Lexical source for real, database-backed multi-option distractors. When
     * unbound (or when the row is absent) THE RIP degrades to its synthetic
     * empty-DB fallback instead of inventing English meanings.
     */
    private val lexicalStore: LexicalCatalogStore? = null,
    private val scheduler: SrsScheduler = DualTrackSm2Engine,
    scope: CoroutineScope,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : BaseStateHolder<TheRipState, TheRipEffect>(scope, TheRipState()) {

    fun refreshQueue() {
        if (currentState.isLoading) return
        updateState { it.copy(isLoading = true, errorMessage = null) }
        launch {
            runCatching { srsQueue.dueSchedules(nowMillis(), limit = QUEUE_LIMIT) }
                .onSuccess { schedules ->
                    val items = schedules.map { schedule ->
                        TheRipReviewItem.from(
                            itemId = "${schedule.itemType.databaseKey}:${schedule.itemRefId}",
                            schedule = schedule,
                        )
                    }
                    updateState {
                        it.copy(
                            isLoading = false,
                            dueCount = items.size,
                            queue = items,
                        )
                    }
                }
                .onFailure { error ->
                    val message = error.message ?: "Unable to load the review queue"
                    updateState { it.copy(isLoading = false, errorMessage = message) }
                    emitEffect(TheRipEffect.ShowError(message))
                }
        }
    }

    fun selectMode(mode: TheRipMode) {
        updateState { it.copy(mode = mode) }
        if (mode == TheRipMode.DUE_QUEUE && currentState.queue.isEmpty()) refreshQueue()
    }

    fun selectTab(tab: TheRipTab) {
        updateState { it.copy(tab = tab) }
    }

    /**
     * Deep-link a specific item into the drawer.
     *
     * Resolution order: current queue -> injected catalog -> lightweight stub,
     * so a stale archive link still opens the correct stroke geometry.
     */
    fun openItem(itemId: String) {
        val existing = currentState.queue.firstOrNull { it.itemId == itemId }
        if (existing != null) {
            applySelection(existing)
            return
        }
        val literal = TheRipReviewItem.literalOf(itemId)
        updateState {
            it.copy(
                isLoading = true,
                errorMessage = null,
                tab = TheRipTab.STROKE_DRAWER,
                selectedItemId = itemId,
            )
        }
        launch {
            val storedSchedule = loadSchedule(itemId)
            val item = hydrateItem(itemId, literal, storedSchedule)
            applySelection(item)
        }
    }

    /**
     * Build a review item from real database rows.
     *
     * Lexical deep links (`lex:1201`) hydrate the headword, reading, gloss and
     * distractors from `lexical_items`; kanji deep links hydrate stroke geometry
     * from `script_characters`. Only when neither store can answer does the item
     * remain a bare literal, which is the synthetic empty-DB fallback.
     */
    private suspend fun hydrateItem(
        itemId: String,
        literal: String,
        schedule: SrsSchedule?,
    ): TheRipReviewItem {
        val character = catalog?.character(literal)
        val lexical = loadLexical(itemId, literal)
        val distractors = loadDistractors(lexical)
        val reading = lexical?.primaryReading
        val gloss = lexical?.glossEn
        return TheRipReviewItem(
            itemId = itemId,
            literal = literal,
            reading = reading,
            gloss = gloss,
            masteryStage = schedule?.masteryStage ?: MasteryStage.GUIDED,
            strokePathsJson = character?.strokePathsJson,
            dueAtMillis = schedule?.nextDueAtMillis,
            readingOptions = buildChoices(
                correct = reading,
                distractors = distractors.map { it.primaryReading },
                seed = itemId.hashCode(),
            ),
            meaningOptions = buildChoices(
                correct = gloss,
                distractors = distractors.map { it.glossEn },
                seed = itemId.hashCode() * 31,
            ),
            correctMeaning = gloss,
            fromDatabase = lexical != null || character != null,
        )
    }

    private suspend fun loadLexical(itemId: String, literal: String): LexicalItemSummary? {
        val store = lexicalStore ?: return null
        if (itemTypeOf(itemId) != ItemType.LEX) return null
        val lexId = literal.toLongOrNull() ?: return null
        return runCatching { store.lexicalItem(lexId) }.getOrNull()
    }

    private suspend fun loadDistractors(lexical: LexicalItemSummary?): List<LexicalItemSummary> {
        val store = lexicalStore ?: return emptyList()
        val correct = lexical ?: return emptyList()
        return runCatching {
            store.lexicalDistractors(
                correctReading = correct.primaryReading,
                correctGloss = correct.glossEn,
                limit = DISTRACTOR_COUNT,
            )
        }.getOrElse { emptyList() }
            .distinctBy { it.primaryReading }
            .take(DISTRACTOR_COUNT)
    }

    /** Correct choice first, then real distractors, rotated by a stable seed. */
    private fun buildChoices(correct: String?, distractors: List<String>, seed: Int): List<String> {
        if (correct.isNullOrBlank()) return emptyList()
        val choices = (listOf(correct) + distractors)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(DISTRACTOR_COUNT + 1)
        if (choices.size <= 1) return choices
        val offset = (seed and Int.MAX_VALUE) % choices.size
        return choices.drop(offset) + choices.take(offset)
    }

    fun toggleHint() {
        updateState {
            val opening = !it.hintUsed
            it.copy(hintUsed = opening, hintConsumed = it.hintConsumed || opening)
        }
    }

    fun onStrokeCompleted(strokeIndex: Int, totalStrokes: Int, wrongOrderCount: Int) {
        updateState {
            it.copy(
                completedStrokes = (strokeIndex + 1).coerceAtMost(totalStrokes),
                totalStrokes = totalStrokes,
                wrongOrderCount = wrongOrderCount,
            )
        }
    }

    /**
     * Persist the review outcome for the selected item.
     *
     * Grading is evidence-based: the caller reports whether the reading and
     * meaning steps were actually solved. A step left `null` was never
     * attempted, so the review can never claim a clean first try and
     * [DualTrackSm2Engine] caps it at `q <= 3` (hint) or `q = 2` (lapse).
     *
     * Lexical items land in the `LEX` track and kanji in the `KANJI` track, so
     * a missed stroke can never penalise a grammar socket from the same
     * sentence.
     */
    fun completeReview(
        readingSolved: Boolean? = null,
        meaningSolved: Boolean? = null,
        usedHint: Boolean = currentState.hintUsed,
        wrongOrderCount: Int = currentState.wrongOrderCount,
    ) {
        val item = currentState.selectedItem ?: return
        val solvedSteps = (if (readingSolved == true) 1 else 0) +
            (if (meaningSolved == true) 1 else 0)
        val mistakes = listOfNotNull(readingSolved, meaningSolved).count { !it }
        val result = SrsReviewResult(
            requiredSteps = REVIEW_REQUIRED_STEPS,
            solvedSteps = solvedSteps,
            mistakes = mistakes,
            // Opening the hint drawer counts even when the caller forgets to pass
            // it, and keeps counting after the drawer is closed again.
            usedHint = usedHint || currentState.hintUsed || currentState.hintConsumed,
            wrongOrderCount = wrongOrderCount,
        )
        launch {
            val existing = loadSchedule(item.itemId) ?: SrsSchedule(
                itemType = itemTypeOf(item.itemId),
                itemRefId = item.literal,
                masteryStage = item.masteryStage,
                nextDueAtMillis = item.dueAtMillis ?: 0L,
            )
            val next = scheduler.schedule(existing, result, nowMillis())
            runCatching { srsQueue.upsert(next) }
                .onSuccess {
                    emitEffect(TheRipEffect.ReviewRecorded(item.itemId, scheduler.quality(result)))
                    updateState { it.copy(hintUsed = false, hintConsumed = false) }
                }
                .onFailure { error ->
                    emitEffect(TheRipEffect.ShowError(error.message ?: "Unable to save the review"))
                }
        }
    }

    /** Resolve the SRS track from the qualified item id (`lex:`, `kanji:`, ...). */
    private fun itemTypeOf(itemId: String): ItemType {
        val prefix = itemId.substringBefore(':', missingDelimiterValue = "")
        return ItemType.fromDatabaseKey(prefix) ?: ItemType.KANJI
    }

    private suspend fun loadSchedule(itemId: String): SrsSchedule? {
        val literal = TheRipReviewItem.literalOf(itemId)
        val itemType = itemTypeOf(itemId)
        return runCatching {
            // `scheduleFor` reads by primary key, not by due time, so a deep link
            // to a not-yet-due item keeps its EF / interval / mastery history.
            srsQueue.scheduleFor(itemType, literal)
                ?: currentState.queue.firstOrNull { it.itemId == itemId }?.let { queued ->
                    SrsSchedule(
                        itemType = itemType,
                        itemRefId = literal,
                        masteryStage = queued.masteryStage,
                        nextDueAtMillis = queued.dueAtMillis ?: 0L,
                    )
                }
        }.getOrNull()
    }

    private fun applySelection(item: TheRipReviewItem) {
        val strokes = item.strokePathsJson
            ?.let { runCatching { SvgPathSampler.sampleStrokesJson(it) }.getOrNull() }
            ?: emptyList()
        updateState {
            it.copy(
                isLoading = false,
                selectedItemId = item.itemId,
                selectedItem = item,
                totalStrokes = strokes.size,
                completedStrokes = 0,
                wrongOrderCount = 0,
                hintUsed = false,
                hintConsumed = false,
            )
        }
        emitEffect(TheRipEffect.ItemOpened(item.itemId))
    }

    private companion object {
        const val QUEUE_LIMIT = 10

        /** THE RIP always requires both the reading and meaning steps. */
        const val REVIEW_REQUIRED_STEPS = 2

        /** Three real distractors plus the correct choice keeps the tray playable. */
        const val DISTRACTOR_COUNT = 3
    }
}
