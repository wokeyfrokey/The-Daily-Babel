package com.dailybabel.shared.domain.models

import com.dailybabel.shared.domain.srs.MasteryStage

/**
 * Explicit furigana visibility (spec 11 §2).
 *
 * A boolean cannot tell the learner *why* ruby is hidden, so every page derives
 * one of these four modes. [TARGET_BLANKED_TEST] and [LOCKED_BENCHMARK] are
 * deliberate, badged states — never a silent rendering bug.
 */
enum class FuriganaDisplayMode {
    /** Ruby rendered above every kanji (N5 Stage 1 default). */
    VISIBLE,

    /** Hidden by Kumon Stage 2/3 or JLPT tier scaffolding; toggleable via hint. */
    FADED_BY_MASTERY,

    /** The target jukugo's reading is the puzzle: render `[ ？ ]` above it. */
    TARGET_BLANKED_TEST,

    /** Benchmark Skip Test: ruby is locked off and explicitly badged. */
    LOCKED_BENCHMARK,
}

/**
 * Per-page Kanji Hint Toggle state (spec 11 §4.2).
 *
 * Toggling is session-scoped: the next block resets to the learner's default
 * Kumon/tier mode. A hint is never punitive (no hearts), it only caps the SM-2
 * quality at `q = 3` through `SrsReviewResult.usedHint`.
 */
data class KanjiHintState(
    val displayMode: FuriganaDisplayMode,
    val isHintActive: Boolean = false,
    val isToggleEnabled: Boolean = displayMode != FuriganaDisplayMode.LOCKED_BENCHMARK,
) {
    /** True when `[漢字|かな]` ruby should be painted. */
    val isRubyVisible: Boolean
        get() = when (displayMode) {
            FuriganaDisplayMode.VISIBLE -> true
            FuriganaDisplayMode.FADED_BY_MASTERY -> isHintActive
            // Context kanji stay readable; only the target jukugo is blanked.
            FuriganaDisplayMode.TARGET_BLANKED_TEST -> true
            FuriganaDisplayMode.LOCKED_BENCHMARK -> false
        }

    /** True when the target jukugo renders `[ ？ ]` instead of its reading. */
    val isTargetBlanked: Boolean
        get() = displayMode == FuriganaDisplayMode.TARGET_BLANKED_TEST

    /**
     * Whether this reveal should be recorded as hint assistance. A forced-on
     * toggle during a mastery-faded read counts; the benchmark lock never does.
     */
    val countsAsHint: Boolean
        get() = displayMode == FuriganaDisplayMode.FADED_BY_MASTERY && isHintActive

    fun withHintActive(active: Boolean): KanjiHintState = when {
        !isToggleEnabled -> this
        displayMode != FuriganaDisplayMode.FADED_BY_MASTERY -> this
        else -> copy(isHintActive = active)
    }

    companion object {
        /**
         * Default mode for a block.
         *
         * @param stage the learner's persisted Kumon mastery stage.
         * @param isBenchmarkTest true for the N5 Placement Benchmark edition.
         * @param targetIsPuzzle true when the target reading IS the question
         *   (Kanji Magnifier, THE RIP hiraganization).
         */
        fun forBlock(
            stage: MasteryStage = MasteryStage.GUIDED,
            isBenchmarkTest: Boolean = false,
            targetIsPuzzle: Boolean = false,
        ): KanjiHintState {
            val mode = when {
                isBenchmarkTest -> FuriganaDisplayMode.LOCKED_BENCHMARK
                targetIsPuzzle -> FuriganaDisplayMode.TARGET_BLANKED_TEST
                stage == MasteryStage.GUIDED -> FuriganaDisplayMode.VISIBLE
                else -> FuriganaDisplayMode.FADED_BY_MASTERY
            }
            return KanjiHintState(displayMode = mode)
        }
    }
}

/** Convenience: the ruby visibility an SM-2 review should record for this state. */
fun KanjiHintState.toUsedHint(): Boolean = countsAsHint

/** Convenience: the furigana mode a screen should render for this state. */
fun KanjiHintState.toDisplayMode(): FuriganaDisplayMode = displayMode
