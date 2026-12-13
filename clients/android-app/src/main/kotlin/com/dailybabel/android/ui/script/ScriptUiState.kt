package com.dailybabel.android.ui.script

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailybabel.android.ui.components.StrokePath
import com.dailybabel.android.ui.components.StrokePoint
import com.dailybabel.android.ui.components.strokePathsFromJson
import com.dailybabel.shared.presentation.script.ScriptCharacterTile
import com.dailybabel.shared.presentation.script.ScriptEffect
import com.dailybabel.shared.presentation.script.ScriptState
import com.dailybabel.shared.presentation.script.ScriptStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which syllabary a kana cell belongs to. */
enum class KanaScript(val label: String) {
    Hiragana("ひらがな"),
    Katakana("カタカナ")
}

/** One gojūon row, e.g. あ行 / ア行. */
@Immutable
data class KanaRow(
    val label: String,
    val katakanaLabel: String,
    val hiragana: List<String>,
    val katakana: List<String>
)

@Immutable
data class KanaSelection(
    val glyph: String,
    val script: KanaScript,
    val rowLabel: String
)

@Immutable
data class LookAlikeChallenge(
    val left: String,
    val right: String,
    val target: String,
    val hint: String
)

@Immutable
data class ScriptUiState(
    val rows: List<KanaRow> = DefaultKanaRows,
    val selection: KanaSelection = KanaSelection("あ", KanaScript.Hiragana, "あ行"),
    val drillStrokes: List<StrokePath> = emptyList(),
    /** Index of the stroke the drill is currently asking for (spec 03 §2.3). */
    val completedStrokes: Int = 0,
    val stage: Int = 1,
    val lastStrokeAccepted: Boolean? = null,
    val stageHint: String = "Guided: trace the ghost path from the amber start circle.",
    val challenges: List<LookAlikeChallenge> = DefaultLookAlikes,
    val activeChallengeIndex: Int = 0,
    val lastAnswerCorrect: Boolean? = null,
    val placementDialogVisible: Boolean = false,
    val placementQueued: Boolean = false
) {
    val activeChallenge: LookAlikeChallenge?
        get() = challenges.getOrNull(
            if (challenges.isEmpty()) 0 else activeChallengeIndex.mod(challenges.size)
        )

    val totalKana: Int
        get() = rows.sumOf { it.hiragana.size + it.katakana.size }

    val stageLabel: String
        get() = when (stage) {
            1 -> "Mastery Stage 1 · Guided"
            2 -> "Mastery Stage 2 · Semi-scaffolded"
            else -> "Mastery Stage 3 · Blind mastery"
        }
}

sealed interface ScriptUiEvent {
    data class SelectKana(val glyph: String, val script: KanaScript, val rowLabel: String) : ScriptUiEvent
    data object AdvanceMasteryStage : ScriptUiEvent
    data class SubmitStroke(val points: List<StrokePoint>) : ScriptUiEvent
    data class AnswerLookAlike(val glyph: String) : ScriptUiEvent
    data object NextLookAlike : ScriptUiEvent
    data object OpenPlacementTest : ScriptUiEvent
    data object DismissPlacementTest : ScriptUiEvent
    data object StartPlacementTest : ScriptUiEvent
}

/**
 * Script Lab ViewModel — thin adapter over the shared [ScriptStateHolder].
 *
 * The 92-kana inventory and the Circle-Drag session live in `shared/`; this
 * class projects them into the UI model and forwards every normalized drag
 * sample to [ScriptStateHolder.onTouch].
 */
class ScriptViewModel(
    private val holder: ScriptStateHolder
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScriptUiState())
    val uiState: StateFlow<ScriptUiState> = _uiState.asStateFlow()

    private var autoSelected = false

    init {
        viewModelScope.launch {
            holder.state.collect { shared ->
                if (!autoSelected && shared.selectedLiteral == null && shared.rows.isNotEmpty()) {
                    autoSelected = true
                    holder.selectCharacter("あ")
                }
                _uiState.update { ui -> ui.withShared(shared) }
            }
        }
        viewModelScope.launch {
            holder.effects.collect { effect ->
                when (effect) {
                    is ScriptEffect.CharacterMastered -> _uiState.update {
                        it.copy(
                            lastStrokeAccepted = true,
                            stageHint = "「${effect.literal}」 mastered. Clean repeats hold the stage."
                        )
                    }

                    is ScriptEffect.StrokeRejected -> _uiState.update {
                        it.copy(lastStrokeAccepted = false, stageHint = effect.message)
                    }

                    is ScriptEffect.ShowToast -> _uiState.update {
                        it.copy(stageHint = effect.message)
                    }

                    ScriptEffect.PlacementTestUnlocked -> _uiState.update {
                        it.copy(placementQueued = true)
                    }
                }
            }
        }
        holder.loadAll()
    }

    fun onEvent(event: ScriptUiEvent) {
        when (event) {
            is ScriptUiEvent.SelectKana -> {
                _uiState.update {
                    it.copy(
                        selection = KanaSelection(event.glyph, event.script, event.rowLabel),
                        drillStrokes = emptyList(),
                        completedStrokes = 0,
                        lastStrokeAccepted = null
                    )
                }
                holder.selectCharacter(event.glyph)
            }

            ScriptUiEvent.AdvanceMasteryStage -> _uiState.update {
                val next = (it.stage % 3) + 1
                it.copy(stage = next, stageHint = hintForStage(next))
            }

            is ScriptUiEvent.SubmitStroke -> {
                // Every sample is already normalised to 0f..1f by the canvas.
                event.points.forEach { point -> holder.onTouch(point.x, point.y) }
            }

            is ScriptUiEvent.AnswerLookAlike -> _uiState.update { state ->
                val challenge = state.activeChallenge ?: return@update state
                state.copy(lastAnswerCorrect = event.glyph == challenge.target)
            }

            ScriptUiEvent.NextLookAlike -> _uiState.update { state ->
                if (state.challenges.isEmpty()) return@update state
                state.copy(
                    activeChallengeIndex = (state.activeChallengeIndex + 1) % state.challenges.size,
                    lastAnswerCorrect = null
                )
            }

            ScriptUiEvent.OpenPlacementTest -> _uiState.update {
                it.copy(placementDialogVisible = true)
            }

            ScriptUiEvent.DismissPlacementTest -> _uiState.update {
                it.copy(placementDialogVisible = false)
            }

            ScriptUiEvent.StartPlacementTest -> _uiState.update {
                it.copy(placementDialogVisible = false, placementQueued = true)
            }
        }
    }

    private fun hintForStage(stage: Int): String = when (stage) {
        1 -> "Guided: trace the ghost path from the amber start circle."
        2 -> "Semi-scaffolded: only the numbered start circles remain."
        else -> "Blind mastery: blank grid. Recall the order unaided."
    }
}

// ---------------------------------------------------------------------------
// shared -> UI projection
// ---------------------------------------------------------------------------

private fun ScriptUiState.withShared(shared: ScriptState): ScriptUiState {
    val projectedRows = shared.rows.toKanaRows()
    return copy(
        rows = projectedRows.ifEmpty { rows },
        selection = shared.selectedLiteral?.let { literal ->
            KanaSelection(
                glyph = literal,
                script = if (literal.firstOrNull()?.isKatakana() == true) {
                    KanaScript.Katakana
                } else {
                    KanaScript.Hiragana
                },
                rowLabel = rowLabelFor(literal)
            )
        } ?: selection,
        drillStrokes = if (shared.selectedStrokePathsJson != null) {
            strokePathsFromJson(shared.selectedStrokePathsJson)
        } else {
            drillStrokes
        },
        completedStrokes = shared.completedStrokes,
        lastStrokeAccepted = when {
            shared.errorMessage != null -> false
            shared.totalStrokes > 0 && shared.isCurrentStrokeComplete -> true
            else -> lastStrokeAccepted
        }
    )
}

private fun Map<String, List<ScriptCharacterTile>>.toKanaRows(): List<KanaRow> =
    entries
        .sortedBy { (label, _) ->
            DefaultKanaRows.indexOfFirst { row -> row.label == label }
                .takeIf { it >= 0 } ?: Int.MAX_VALUE
        }
        .map { (label, tiles) ->
            KanaRow(
                label = label,
                katakanaLabel = label.toKatakanaLabel(),
                hiragana = tiles.map { it.literal }.filter { it.firstOrNull()?.isHiragana() == true },
                katakana = tiles.map { it.literal }.filter { it.firstOrNull()?.isKatakana() == true }
            )
        }

private fun String.toKatakanaLabel(): String =
    map { char ->
        if (char in '\u3041'..'\u3096') (char.code + 0x60).toChar() else char
    }.joinToString("")

private fun rowLabelFor(literal: String): String {
    val glyph = literal.firstOrNull() ?: return DefaultKanaRows.first().label
    return DefaultKanaRows.firstOrNull { row ->
        row.hiragana.any { it.firstOrNull() == glyph } ||
            row.katakana.any { it.firstOrNull() == glyph }
    }?.label ?: DefaultKanaRows.first().label
}

private fun Char.isHiragana(): Boolean = this in '\u3041'..'\u309F'

private fun Char.isKatakana(): Boolean = this in '\u30A1'..'\u30FF'

private fun String.kanaRow(): List<String> = map { it.toString() }

/** Canonical gojūon inventory: 46 hiragana + 46 katakana = 92 cells. */
val DefaultKanaRows: List<KanaRow> = listOf(
    KanaRow("あ行", "ア行", "あいうえお".kanaRow(), "アイウエオ".kanaRow()),
    KanaRow("か行", "カ行", "かきくけこ".kanaRow(), "カキクケコ".kanaRow()),
    KanaRow("さ行", "サ行", "さしすせそ".kanaRow(), "サシスセソ".kanaRow()),
    KanaRow("た行", "タ行", "たちつてと".kanaRow(), "タチツテト".kanaRow()),
    KanaRow("な行", "ナ行", "なにぬねの".kanaRow(), "ナニヌネノ".kanaRow()),
    KanaRow("は行", "ハ行", "はひふへほ".kanaRow(), "ハヒフヘホ".kanaRow()),
    KanaRow("ま行", "マ行", "まみむめも".kanaRow(), "マミムメモ".kanaRow()),
    KanaRow("や行", "ヤ行", "やゆよ".kanaRow(), "ヤユヨ".kanaRow()),
    KanaRow("ら行", "ラ行", "らりるれろ".kanaRow(), "ラリルレロ".kanaRow()),
    KanaRow("わ行", "ワ行", "わをん".kanaRow(), "ワヲン".kanaRow())
)

val DefaultLookAlikes: List<LookAlikeChallenge> = listOf(
    LookAlikeChallenge(
        left = "シ",
        right = "ツ",
        target = "ツ",
        hint = "Two short upper dashes, one long sweep from the top right."
    ),
    LookAlikeChallenge(
        left = "ソ",
        right = "ン",
        target = "ソ",
        hint = "One high dot, then a long stroke sweeping down-left."
    ),
    LookAlikeChallenge(
        left = "シ",
        right = "ツ",
        target = "シ",
        hint = "The short dashes sit lower and lean left; the long stroke rises."
    ),
    LookAlikeChallenge(
        left = "ソ",
        right = "ン",
        target = "ン",
        hint = "The low dash rises to the right, joined by a shallow curve."
    )
)


