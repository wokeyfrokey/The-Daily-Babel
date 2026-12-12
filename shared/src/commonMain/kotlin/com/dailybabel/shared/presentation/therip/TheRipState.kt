package com.dailybabel.shared.presentation.therip

import com.dailybabel.shared.domain.srs.MasteryStage
import com.dailybabel.shared.domain.srs.SrsSchedule
import com.dailybabel.shared.presentation.base.UiEffect
import com.dailybabel.shared.presentation.base.UiState

/** Loop 2 top-level mode toggle. */
enum class TheRipMode {
    /** SM-2 due queue: kanji missed in newspapers. */
    DUE_QUEUE,

    /** Anytime offline lab: browse/search unlocked kanji. */
    ANYTIME_LAB,
}

/** Loop 2 tabs. */
enum class TheRipTab {
    STROKE_DRAWER,
    HIRAGANIZATION,
}

/** One reviewable item rendered by THE RIP. */
data class TheRipReviewItem(
    val itemId: String,
    val literal: String,
    val reading: String? = null,
    val gloss: String? = null,
    val masteryStage: MasteryStage = MasteryStage.GUIDED,
    val strokePathsJson: String? = null,
    val dueAtMillis: Long? = null,
) {
    companion object {
        fun from(itemId: String, schedule: SrsSchedule? = null): TheRipReviewItem {
            val literal = literalOf(itemId)
            return TheRipReviewItem(
                itemId = itemId,
                literal = literal,
                masteryStage = schedule?.masteryStage ?: MasteryStage.GUIDED,
                dueAtMillis = schedule?.nextDueAtMillis,
            )
        }

        /**
         * Accepts both bare literals (`食`) and qualified deep-link ids
         * (`kanji:食`, `lex:1234`).
         */
        fun literalOf(itemId: String): String =
            if (':' in itemId) itemId.substringAfter(':') else itemId
    }
}

/**
 * THE RIP state.
 *
 * [deepLinkItemId] is set by [TheRipStateHolder.openItem] and survives tab and
 * mode switches, which is how the newspaper deep-links a missed kanji into the
 * stroke drawer.
 */
data class TheRipState(
    val isLoading: Boolean = false,
    val mode: TheRipMode = TheRipMode.DUE_QUEUE,
    val tab: TheRipTab = TheRipTab.STROKE_DRAWER,
    val dueCount: Int = 0,
    val queue: List<TheRipReviewItem> = emptyList(),
    val selectedItemId: String? = null,
    val selectedItem: TheRipReviewItem? = null,
    val hintUsed: Boolean = false,
    val wrongOrderCount: Int = 0,
    val completedStrokes: Int = 0,
    val totalStrokes: Int = 0,
    val errorMessage: String? = null,
) : UiState {

    val hasSelection: Boolean
        get() = selectedItem != null

    val strokeProgressPercent: Int
        get() = if (totalStrokes <= 0) 0 else (completedStrokes * 100 / totalStrokes).coerceIn(0, 100)
}

sealed interface TheRipEffect : UiEffect {
    data class ItemOpened(val itemId: String) : TheRipEffect
    data class ReviewRecorded(val itemId: String, val quality: Int) : TheRipEffect
    data class ShowError(val message: String) : TheRipEffect
}
