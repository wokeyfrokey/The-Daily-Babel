package com.dailybabel.shared.presentation.script

import com.dailybabel.shared.domain.srs.MasteryStage
import com.dailybabel.shared.presentation.base.UiEffect
import com.dailybabel.shared.presentation.base.UiState

/** Loop 1 top-level script choice. */
enum class ScriptTab(val scriptType: String) {
    HIRAGANA("hiragana"),
    KATAKANA("katakana"),
}

/** Loop 1 activity within a script tab. */
enum class ScriptLabMode {
    STROKE_PRACTICE,
    DISCRIMINATION,
}

/** One tile in the gojūon grid. */
data class ScriptCharacterTile(
    val literal: String,
    val row: String,
    val strokeCount: Int,
    val known: Boolean = false,
)

/**
 * Script Lab state (Loop 1: Kana Super Identifier).
 *
 * [rows] is already grouped by gojūon row for the grid; [activeStroke] is the
 * live circle-drag state for the currently selected character.
 */
data class ScriptState(
    val isLoading: Boolean = false,
    val tab: ScriptTab = ScriptTab.HIRAGANA,
    val mode: ScriptLabMode = ScriptLabMode.STROKE_PRACTICE,
    val rows: Map<String, List<ScriptCharacterTile>> = emptyMap(),
    val selectedLiteral: String? = null,
    val selectedStrokePathsJson: String? = null,
    val totalStrokes: Int = 0,
    val completedStrokes: Int = 0,
    val masteryStage: MasteryStage = MasteryStage.GUIDED,
    val wrongOrderCount: Int = 0,
    val isCurrentStrokeComplete: Boolean = false,
    val errorMessage: String? = null,
) : UiState {

    val strokeProgressPercent: Int
        get() = if (totalStrokes <= 0) {
            0
        } else {
            ((completedStrokes.toFloat() / totalStrokes) * 100f).toInt().coerceIn(0, 100)
        }

    val hasSelection: Boolean
        get() = selectedLiteral != null
}

sealed interface ScriptEffect : UiEffect {
    data class ShowToast(val message: String) : ScriptEffect
    data class StrokeRejected(val message: String) : ScriptEffect
    data class CharacterMastered(val literal: String) : ScriptEffect
    data object PlacementTestUnlocked : ScriptEffect
}
