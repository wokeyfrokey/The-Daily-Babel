package com.dailybabel.shared.domain.models

import com.dailybabel.shared.domain.srs.MasteryStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Spec 11: four explicit furigana modes plus the hint toggle contract. */
class KanjiHintStateTest {

    @Test
    fun `guided stage shows ruby and is not a hint`() {
        val state = KanjiHintState.forBlock(stage = MasteryStage.GUIDED)
        assertEquals(FuriganaDisplayMode.VISIBLE, state.displayMode)
        assertTrue(state.isRubyVisible)
        assertFalse(state.countsAsHint)
    }

    @Test
    fun `faded mastery hides ruby until the hint is toggled on`() {
        val hidden = KanjiHintState.forBlock(stage = MasteryStage.SEMI_SCAFFOLDED)
        assertEquals(FuriganaDisplayMode.FADED_BY_MASTERY, hidden.displayMode)
        assertFalse(hidden.isRubyVisible)
        assertFalse(hidden.countsAsHint)

        val revealed = hidden.withHintActive(true)
        assertTrue(revealed.isRubyVisible)
        assertTrue(revealed.countsAsHint)
    }

    @Test
    fun `kanji magnifier target stays blanked even with the hint on`() {
        val state = KanjiHintState.forBlock(targetIsPuzzle = true)
            .withHintActive(true)
        assertEquals(FuriganaDisplayMode.TARGET_BLANKED_TEST, state.displayMode)
        assertTrue(state.isTargetBlanked)
        assertTrue(state.isRubyVisible)
    }

    @Test
    fun `benchmark locks the toggle and never records a hint`() {
        val state = KanjiHintState.forBlock(isBenchmarkTest = true).withHintActive(true)
        assertEquals(FuriganaDisplayMode.LOCKED_BENCHMARK, state.displayMode)
        assertFalse(state.isToggleEnabled)
        assertFalse(state.isRubyVisible)
        assertFalse(state.countsAsHint)
    }
}
