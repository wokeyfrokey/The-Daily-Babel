package com.dailybabel.android.ui.script

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.dailybabel.android.ui.components.StrokePath
import com.dailybabel.android.ui.components.StrokePoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.PI
import kotlin.math.sin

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
            1 -> "Kumon Stage 1 · Guided"
            2 -> "Kumon Stage 2 · Semi-scaffolded"
            else -> "Kumon Stage 3 · Blind mastery"
        }
}

sealed interface ScriptUiEvent {
    data class SelectKana(val glyph: String, val script: KanaScript, val rowLabel: String) : ScriptUiEvent
    data object AdvanceKumonStage : ScriptUiEvent
    data class SubmitStroke(val points: List<StrokePoint>) : ScriptUiEvent
    data class AnswerLookAlike(val glyph: String) : ScriptUiEvent
    data object NextLookAlike : ScriptUiEvent
    data object OpenPlacementTest : ScriptUiEvent
    data object DismissPlacementTest : ScriptUiEvent
    data object StartPlacementTest : ScriptUiEvent
}

/**
 * Script Lab ViewModel — the 92-kana inventory, Kumon stage, and look-alike
 * discrimination. Stroke geometry is normalized UI data; validation itself
 * stays in `shared/`.
 */
class ScriptViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(
        ScriptUiState(
            drillStrokes = sampleDrillStrokes("あ")
        )
    )
    val uiState: StateFlow<ScriptUiState> = _uiState.asStateFlow()

    fun onEvent(event: ScriptUiEvent) {
        when (event) {
            is ScriptUiEvent.SelectKana -> _uiState.update {
                it.copy(
                    selection = KanaSelection(event.glyph, event.script, event.rowLabel),
                    drillStrokes = sampleDrillStrokes(event.glyph),
                    lastStrokeAccepted = null,
                    stageHint = hintForStage(it.stage)
                )
            }

            ScriptUiEvent.AdvanceKumonStage -> _uiState.update {
                val next = (it.stage % 3) + 1
                it.copy(stage = next, stageHint = hintForStage(next))
            }

            is ScriptUiEvent.SubmitStroke -> _uiState.update {
                it.copy(
                    lastStrokeAccepted = event.points.size >= 2,
                    stageHint = if (event.points.size >= 2) {
                        "Stroke recorded. Three clean repetitions unlock the next stage."
                    } else {
                        "Start from the amber circle and drag through the whole stroke."
                    }
                )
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

/**
 * Placeholder stroke geometry until KanjiVG paths are wired in M4.
 *
 * Deterministic per glyph (no randomness), normalized to `0.0..1.0`, so the
 * canvas and downstream validator share one contract.
 */
fun sampleDrillStrokes(glyph: String): List<StrokePath> {
    val seed = glyph.firstOrNull()?.code ?: 0x3042
    val strokeCount = 2 + seed % 2
    return (0 until strokeCount).map { index ->
        val startX = 0.22f + index * 0.14f
        val startY = 0.18f + index * 0.06f
        val points = (0..8).map { step ->
            val t = step / 8f
            StrokePoint(
                x = (startX + t * 0.34f + 0.03f * sin((t * PI).toFloat())).coerceIn(0.05f, 0.95f),
                y = (startY + t * 0.62f).coerceIn(0.05f, 0.95f)
            )
        }
        StrokePath(points = points, order = index + 1)
    }
}

