package com.dailybabel.shared.presentation.newspaper

import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.domain.newspaper.NewsroomRole
import com.dailybabel.shared.domain.srs.MasteryStage
import com.dailybabel.shared.domain.telemetry.EditionGradingSummary
import com.dailybabel.shared.presentation.base.UiEffect
import com.dailybabel.shared.presentation.base.UiState

/**
 * One desk on the Edition Dashboard: a newsroom role bound to one block.
 *
 * `completed` drives the completion stamp; the Play button stays available for
 * a re-read, but a second completion never double-counts grading telemetry.
 */
data class DeskTaskCard(
    val role: NewsroomRole,
    val blockId: Long,
    val blockOrder: Int,
    val completed: Boolean = false,
    val minigameType: String = role.minigameType,
)

/**
 * 3-stage hub-and-spoke session (spec 02 §4.2):
 * `Dashboard -> ActiveMinigame -> DistributionGrading`.
 */
sealed interface EditionSessionState : UiState {

    /**
     * Pre-load placeholder (catalog/progress still being read).
     *
     * The live session only ever settles on one of the three v5 stages below;
     * this state exists so the StateHolder is never constructed with an
     * invented edition.
     */
    data object Loading : EditionSessionState

    data class Dashboard(
        val edition: EditionSummary,
        val desks: List<DeskTaskCard>,
        val percentComplete: Int,
        /** True when every desk is stamped: the "Go to Press" CTA is enabled. */
        val isReadyForPress: Boolean = percentComplete >= 100,
    ) : EditionSessionState

    data class ActiveMinigame(
        val editionId: Long,
        val block: NewspaperBlockDto,
        val role: NewsroomRole,
        val payload: MinigamePayload,
        /**
         * Persisted mastery stage of the block's focus kanji (audit DEF-14):
         * drives `KanjiHintState.forBlock(stage = …)` so furigana scaffolding
         * actually retreats as the learner masters the glyph.
         */
        val masteryStage: MasteryStage = MasteryStage.GUIDED,
    ) : EditionSessionState

    data class DistributionGrading(
        val edition: EditionSummary,
        val summary: EditionGradingSummary,
        /** True once `edition_progress.is_distributed` is set. */
        val isDistributed: Boolean = false,
    ) : EditionSessionState
}

sealed interface EditionEffect : UiEffect {
    data class AutoSaved(val editionId: Long, val percentComplete: Int) : EditionEffect

    data class BlockCompleted(val editionId: Long, val blockId: Long) : EditionEffect

    /** Fired when the last desk is stamped and grading becomes available. */
    data class EditionCompleted(val editionId: Long) : EditionEffect

    data class Published(val editionId: Long) : EditionEffect

    data class ShowError(val message: String) : EditionEffect
}
