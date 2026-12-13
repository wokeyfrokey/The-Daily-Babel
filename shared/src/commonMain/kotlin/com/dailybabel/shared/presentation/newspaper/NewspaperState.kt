package com.dailybabel.shared.presentation.newspaper

import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.domain.model.JlptLevel
import com.dailybabel.shared.presentation.base.UiEffect
import com.dailybabel.shared.presentation.base.UiState

/** One row in the scrollable edition (a minigame block and its solve state). */
data class NewspaperBlockState(
    val blockId: Long,
    val order: Int,
    val minigameType: String,
    val completed: Boolean = false,
)

/**
 * Loop 3 state (The Daily Newspaper).
 *
 * [percentComplete] is the sticky-masthead progress bar and is persisted to
 * `edition_progress` after every solved block — never only on screen exit.
 */
data class NewspaperState(
    val isLoading: Boolean = false,
    val editions: List<EditionSummary> = emptyList(),
    val selectedEditionId: Long? = null,
    val editionTitle: String? = null,
    val blocks: List<NewspaperBlockState> = emptyList(),
    val percentComplete: Int = 0,
    val isSaving: Boolean = false,
    val lastSavedAtMillis: Long? = null,
    val errorMessage: String? = null,
    /** `null` = All tiers, otherwise one of N5..N1 (M7). */
    val selectedJlptFilter: String? = null,
    /** Tiers the learner may open; N5 is always unlocked. */
    val unlockedTiers: Set<String> = JlptLevel.DEFAULT_UNLOCKED,
) : UiState {

    val totalBlocks: Int
        get() = blocks.size

    val completedCount: Int
        get() = blocks.count { it.completed }

    val completedBlockIds: Set<Long>
        get() = blocks.asSequence().filter { it.completed }.map { it.blockId }.toSet()

    val isPublished: Boolean
        get() = totalBlocks > 0 && completedCount == totalBlocks

    val nextIncompleteBlock: NewspaperBlockState?
        get() = blocks.firstOrNull { !it.completed }

    /**
     * Selector rows after the tier filter is applied.
     *
     * Unknown levels from a future pack are never hidden by the unlock gate
     * (only the known N5-N1 ladder can be locked), so a newer bundle still
     * renders on an older client.
     */
    val visibleEditions: List<EditionSummary>
        get() = editions.filter { edition ->
            isTierUnlocked(edition.jlptLevel) &&
                (selectedJlptFilter == null || edition.jlptLevel == selectedJlptFilter)
        }

    /** Tiers present in the catalog and currently unlocked, easiest first. */
    val availableTiers: List<String>
        get() {
            val present = editions.map { it.jlptLevel }.toSet()
            return JlptLevel.ALL.filter { it in present && isTierUnlocked(it) }
        }

    fun isTierUnlocked(level: String?): Boolean {
        val normalized = JlptLevel.normalize(level) ?: return true
        return normalized in unlockedTiers
    }
}

sealed interface NewspaperEffect : UiEffect {
    /** Fired after `edition_progress` accepted an auto-save. */
    data class AutoSaved(
        val editionId: Long,
        val percentComplete: Int,
    ) : NewspaperEffect

    /** Fired when the last block is solved (archive "Published" stamp). */
    data class EditionCompleted(val editionId: Long) : NewspaperEffect

    data class ShowError(val message: String) : NewspaperEffect
}
