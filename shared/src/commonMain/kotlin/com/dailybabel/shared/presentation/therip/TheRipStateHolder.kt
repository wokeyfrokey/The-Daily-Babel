package com.dailybabel.shared.presentation.therip

import com.dailybabel.shared.data.ScriptCatalogStore
import com.dailybabel.shared.data.SrsQueueStore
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
            val character = catalog?.character(literal)
            val item = TheRipReviewItem(
                itemId = itemId,
                literal = literal,
                reading = null,
                masteryStage = storedSchedule?.masteryStage ?: MasteryStage.GUIDED,
                strokePathsJson = character?.strokePathsJson,
                dueAtMillis = storedSchedule?.nextDueAtMillis,
            )
            applySelection(item)
        }
    }

    fun toggleHint() {
        updateState { it.copy(hintUsed = !it.hintUsed) }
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
     * Kanji reviews always land on the word track, so a missed stroke can never
     * penalise a grammar socket from the same sentence.
     */
    fun completeReview(firstTrySuccess: Boolean, wrongOrderCount: Int = currentState.wrongOrderCount) {
        val item = currentState.selectedItem ?: return
        val result = SrsReviewResult(
            firstTrySuccess = firstTrySuccess,
            usedHint = currentState.hintUsed,
            wrongOrderCount = wrongOrderCount,
        )
        launch {
            val existing = loadSchedule(item.itemId) ?: SrsSchedule(
                itemType = ItemType.KANJI,
                itemRefId = item.literal,
                masteryStage = item.masteryStage,
                nextDueAtMillis = item.dueAtMillis ?: 0L,
            )
            val next = scheduler.schedule(existing, result, nowMillis())
            runCatching { srsQueue.upsert(next) }
                .onSuccess {
                    emitEffect(TheRipEffect.ReviewRecorded(item.itemId, scheduler.quality(result)))
                    updateState { it.copy(hintUsed = false) }
                }
                .onFailure { error ->
                    emitEffect(TheRipEffect.ShowError(error.message ?: "Unable to save the review"))
                }
        }
    }

    private suspend fun loadSchedule(itemId: String): SrsSchedule? {
        val literal = TheRipReviewItem.literalOf(itemId)
        val prefix = itemId.substringBefore(':', missingDelimiterValue = "")
        val itemType = ItemType.fromDatabaseKey(prefix) ?: ItemType.KANJI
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
            )
        }
        emitEffect(TheRipEffect.ItemOpened(item.itemId))
    }

    private companion object {
        const val QUEUE_LIMIT = 10
    }
}
