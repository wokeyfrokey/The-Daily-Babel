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
    /**
     * Japanese reading choices loaded from the database. Always safe to render
     * on the gameplay canvas (zero English). Empty when the item has no
     * database-backed lexeme (empty-DB fallback).
     */
    val readingOptions: List<String> = emptyList(),
    /**
     * English meaning choices loaded from the database. The state only exposes
     * these through the opt-in `? Hint` drawer ([TheRipState.meaningOptions]).
     */
    val meaningOptions: List<String> = emptyList(),
    /** Correct English gloss matching the meaning choice, if any. */
    val correctMeaning: String? = gloss,
    /** True when this item was hydrated from real database rows. */
    val fromDatabase: Boolean = false,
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
    /** True while the `? Hint` drawer is open (drives English visibility). */
    val hintUsed: Boolean = false,
    /**
     * Sticky review evidence: once a hint/scaffold was opened for this item it
     * stays recorded even if the learner closes the drawer before submitting.
     * This is what caps the SM-2 quality at `q = 3`.
     */
    val hintConsumed: Boolean = false,
    val wrongOrderCount: Int = 0,
    val completedStrokes: Int = 0,
    val totalStrokes: Int = 0,
    val errorMessage: String? = null,
) : UiState {

    val hasSelection: Boolean
        get() = selectedItem != null

    /**
     * Japanese reading options from the database, always visible on the canvas.
     * Empty when the item is a synthetic empty-DB fallback.
     */
    val readingOptions: List<String>
        get() = selectedItem?.readingOptions.orEmpty()

    /**
     * English meaning options are gated behind the opt-in `? Hint` drawer:
     * the gameplay canvas stays Japanese-first (zero-English default).
     */
    val meaningOptions: List<String>
        get() = if (hintUsed) selectedItem?.meaningOptions.orEmpty() else emptyList()

    /** True when the `? Hint` drawer is exposing English meanings/explanations. */
    val englishMeaningsVisible: Boolean
        get() = hintUsed

    /** Correct English gloss, exposed only while the hint drawer is open. */
    val correctMeaning: String?
        get() = if (hintUsed) selectedItem?.correctMeaning else null

    /** True when the drawer opened a real database row, not a synthetic sample. */
    val isDatabaseBacked: Boolean
        get() = selectedItem?.fromDatabase == true

    /**
     * True only when the local database produced nothing at all. The client may
     * render curated `RipSamples` **exclusively** in this state; any DB-backed
     * item (even one with sparse distractors) must win.
     */
    val isEmptyDatabaseFallback: Boolean
        get() = !isLoading && queue.isEmpty() && !isDatabaseBacked

    val strokeProgressPercent: Int
        get() = if (totalStrokes <= 0) 0 else (completedStrokes * 100 / totalStrokes).coerceIn(0, 100)
}

sealed interface TheRipEffect : UiEffect {
    data class ItemOpened(val itemId: String) : TheRipEffect
    data class ReviewRecorded(val itemId: String, val quality: Int) : TheRipEffect
    data class ShowError(val message: String) : TheRipEffect
}
