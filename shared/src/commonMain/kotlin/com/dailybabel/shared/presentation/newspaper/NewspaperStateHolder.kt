package com.dailybabel.shared.presentation.newspaper

import com.dailybabel.shared.data.EditionProgressStore
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.domain.model.JlptLevel
import com.dailybabel.shared.presentation.base.BaseStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlin.math.roundToInt

/**
 * Loop 3 StateHolder: editions, blocks and **task-driven auto-save**.
 *
 * Every [completeBlock] call immediately writes the recomputed `0%..100%` to
 * `edition_progress` through [EditionProgressStore]. A [Mutex] serialises the
 * writes so a slow disk can never let an older snapshot overwrite a newer one.
 */
class NewspaperStateHolder(
    private val progressStore: EditionProgressStore,
    private val contentStore: NewspaperContentStore? = null,
    scope: CoroutineScope,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : BaseStateHolder<NewspaperState, NewspaperEffect>(scope, NewspaperState()) {

    private val saveMutex = Mutex()

    fun loadEditions() {
        val store = contentStore ?: return
        updateState { it.copy(isLoading = true, errorMessage = null) }
        launch {
            runCatching { store.editions() }
                .onSuccess { editions ->
                    updateState { it.copy(isLoading = false, editions = editions) }
                }
                .onFailure { error -> fail(error, "Unable to load editions") }
        }
    }

    /**
     * Narrow the edition selector to one JLPT tier (M7).
     *
     * [level] is `null` for "All", or `"N5".."N1"`. Unknown tiers are ignored,
     * and a tier that is still locked by the placement benchmark is refused so
     * the UI can never display content the learner has not unlocked.
     */
    fun selectJlptFilter(level: String?) {
        val normalized = if (level.isNullOrBlank()) null else JlptLevel.normalize(level)
        if (!level.isNullOrBlank() && normalized == null) return
        if (normalized != null && !currentState.isTierUnlocked(normalized)) return
        updateState { it.copy(selectedJlptFilter = normalized) }
    }

    /** Replace the unlocked tier set (Home placement refresh, restoration). */
    fun setUnlockedTiers(tiers: Set<String>) {
        val sanitized = tiers.mapNotNull { JlptLevel.normalize(it) }.toSet() +
            JlptLevel.DEFAULT_UNLOCKED
        updateState { state ->
            state.copy(
                unlockedTiers = sanitized,
                selectedJlptFilter = state.selectedJlptFilter?.takeIf { it in sanitized },
            )
        }
    }

    /** Unlock one tier after its placement benchmark passes. */
    fun unlockTier(level: String) {
        val normalized = JlptLevel.normalize(level) ?: return
        updateState { it.copy(unlockedTiers = it.unlockedTiers + normalized) }
    }

    fun openEdition(editionId: Long) {
        val store = contentStore ?: return
        updateState { it.copy(isLoading = true, errorMessage = null) }
        launch {
            runCatching {
                val blocks = store.blocks(editionId)
                val progress = progressStore.loadProgress(editionId)
                Triple(blocks, progress, editionTitle(editionId))
            }.onSuccess { (blocks, progress, title) ->
                val completed = progress?.completedBlockIds ?: emptySet()
                val blockStates = blocks.map { block ->
                    NewspaperBlockState(
                        blockId = block.blockId,
                        order = block.blockOrder,
                        minigameType = block.minigameType,
                        completed = block.blockId in completed,
                    )
                }
                showEditionInternal(
                    editionId = editionId,
                    title = title,
                    blocks = blockStates,
                    completedBlockIds = completed,
                    lastSavedAtMillis = progress?.lastUpdatedAtMillis,
                )
                updateState { it.copy(isLoading = false) }
            }.onFailure { error -> fail(error, "Unable to open edition") }
        }
    }

    /**
     * Replace the rendered edition (deep link, process restoration, tests).
     *
     * [completedBlockIds] is merged with the supplied block list; the percent is
     * recomputed so a corrupted stored value can never be displayed.
     */
    fun showEdition(
        editionId: Long,
        title: String?,
        blocks: List<NewspaperBlockState>,
        completedBlockIds: Set<Long> = emptySet(),
        lastSavedAtMillis: Long? = null,
    ) {
        showEditionInternal(editionId, title, blocks, completedBlockIds, lastSavedAtMillis)
    }

    /**
     * Mark one minigame block solved and auto-save.
     *
     * Idempotent: solving an already-solved block does not re-write progress.
     */
    fun completeBlock(blockId: Long) {
        val state = currentState
        val editionId = state.selectedEditionId ?: return
        val block = state.blocks.firstOrNull { it.blockId == blockId } ?: return
        if (block.completed) return

        val updatedBlocks = state.blocks.map {
            if (it.blockId == blockId) it.copy(completed = true) else it
        }
        val completedIds = updatedBlocks.asSequence()
            .filter { it.completed }
            .map { it.blockId }
            .toSet()
        val percent = percentOf(updatedBlocks, completedIds)

        setState(
            state.copy(
                blocks = updatedBlocks,
                percentComplete = percent,
                isSaving = true,
            ),
        )

        persist(
            EditionProgressSnapshot(
                editionId = editionId,
                completedBlockIds = completedIds,
                percentComplete = percent,
                lastUpdatedAtMillis = nowMillis(),
            ),
        )

        if (updatedBlocks.isNotEmpty() && completedIds.size == updatedBlocks.size) {
            emitEffect(NewspaperEffect.EditionCompleted(editionId))
        }
    }

    fun dismissError() {
        updateState { it.copy(errorMessage = null) }
    }

    private fun persist(snapshot: EditionProgressSnapshot) {
        launch {
            saveMutex.withLock {
                runCatching { progressStore.saveProgress(snapshot) }
                    .onSuccess {
                        updateState {
                            it.copy(
                                isSaving = false,
                                lastSavedAtMillis = snapshot.lastUpdatedAtMillis,
                            )
                        }
                        emitEffect(
                            NewspaperEffect.AutoSaved(
                                editionId = snapshot.editionId,
                                percentComplete = snapshot.percentComplete,
                            ),
                        )
                    }
                    .onFailure { error ->
                        updateState {
                            it.copy(
                                isSaving = false,
                                errorMessage = error.message ?: "Auto-save failed",
                            )
                        }
                        emitEffect(NewspaperEffect.ShowError(error.message ?: "Auto-save failed"))
                    }
            }
        }
    }

    private fun showEditionInternal(
        editionId: Long,
        title: String?,
        blocks: List<NewspaperBlockState>,
        completedBlockIds: Set<Long>,
        lastSavedAtMillis: Long?,
    ) {
        val merged = blocks.map { it.copy(completed = it.completed || it.blockId in completedBlockIds) }
        val completed = merged.asSequence().filter { it.completed }.map { it.blockId }.toSet()
        setState(
            currentState.copy(
                selectedEditionId = editionId,
                editionTitle = title ?: currentState.editions
                    .firstOrNull { it.editionId == editionId }?.titleTarget,
                blocks = merged,
                percentComplete = percentOf(merged, completed),
                lastSavedAtMillis = lastSavedAtMillis,
                isLoading = false,
                errorMessage = null,
            ),
        )
    }

    private fun editionTitle(editionId: Long): String? =
        currentState.editions.firstOrNull { it.editionId == editionId }?.titleTarget

    private fun percentOf(blocks: List<NewspaperBlockState>, completedIds: Set<Long>): Int {
        if (blocks.isEmpty()) return 0
        val solved = blocks.count { it.blockId in completedIds }
        return ((solved.toFloat() / blocks.size) * 100f).roundToInt().coerceIn(0, 100)
    }

    private fun fail(error: Throwable, fallback: String) {
        val message = error.message ?: fallback
        updateState { it.copy(isLoading = false, errorMessage = message) }
        emitEffect(NewspaperEffect.ShowError(message))
    }
}
