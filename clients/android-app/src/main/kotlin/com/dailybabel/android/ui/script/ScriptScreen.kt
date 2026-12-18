@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.script

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import com.dailybabel.android.ui.components.CircleDragStrokeCanvas
import com.dailybabel.android.ui.components.SpeechRateToggle
import com.dailybabel.android.ui.components.newspaper.DeskMatSurface
import com.dailybabel.android.ui.components.newspaper.LetterBlockTile
import com.dailybabel.android.ui.components.newspaper.PaperElevationLevel
import com.dailybabel.android.ui.components.newspaper.PaperPageFrame
import com.dailybabel.android.ui.components.newspaper.StampOverlaySlot
import com.dailybabel.android.ui.components.newspaper.paperSheet
import com.dailybabel.android.ui.components.newspaper.printedTextInk
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.platform.SpeechEngine

/**
 * Tab 2 — Script / Kana Super Identifier (M3).
 *
 * The full 92-cell inventory (46 hiragana + 46 katakana) grouped by gojūon row,
 * a Circle-Drag stroke drill that fades through Mastery Stages 1–3, look-alike
 * discrimination for シ/ツ and ソ/ン, and the placement skip test gate.
 */
@Composable
fun ScriptScreen(
    modifier: Modifier = Modifier,
    viewModel: ScriptViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val speechEngine: SpeechEngine = koinInject()
    val supportTier = com.dailybabel.android.ui.components.LocalSupportTier.current
    var speechRate by remember(supportTier) { mutableStateOf(supportTier.defaultSpeechRate) }

    DeskMatSurface(modifier = modifier) {
        PaperPageFrame(
            header = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Header(state = state, speechRate = speechRate, onRateChange = { speechRate = it })
                    Spacer(Modifier.height(BabelTheme.spacing.sm))
                    BabelDivider(doubleRule = true)
                }
            },
            footer = {
                Text(
                    text = "Furigana fades as your mastery stage rises; Stage 3 is a blank grid.",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary
                )
            }
        ) {
            StrokeDrillCard(
                state = state,
                onStrokeDrawn = { viewModel.onEvent(ScriptUiEvent.SubmitStroke(it)) },
                onAdvanceStage = { viewModel.onEvent(ScriptUiEvent.AdvanceMasteryStage) }
            )

            LookAlikeCard(
                state = state,
                onAnswer = { viewModel.onEvent(ScriptUiEvent.AnswerLookAlike(it)) },
                onNext = { viewModel.onEvent(ScriptUiEvent.NextLookAlike) }
            )

            KanaGrid(
                state = state,
                onSelect = { glyph, script, rowLabel ->
                    // Every one of the 92 kana cells speaks at the chosen rate.
                    runCatching { speechEngine.speak(glyph, speechRate) }
                    viewModel.onEvent(ScriptUiEvent.SelectKana(glyph, script, rowLabel))
                }
            )

            PlacementCard(
                state = state,
                onOpen = { viewModel.onEvent(ScriptUiEvent.OpenPlacementTest) }
            )
        }
    }

    if (state.placementDialogVisible) {
        AlertDialog(
            onDismissRequest = { viewModel.onEvent(ScriptUiEvent.DismissPlacementTest) },
            containerColor = BabelTheme.colors.paperElevated,
            titleContentColor = BabelTheme.colors.inkPrimary,
            textContentColor = BabelTheme.colors.inkSecondary,
            title = { Text(text = "Skip ahead?") },
            text = {
                Text(
                    text = "The placement test samples every row of the syllabary. " +
                        "Passing unlocks Newspaper Issue #1 without grinding the grid."
                )
            },
            confirmButton = {
                BabelButton(
                    label = "Start placement",
                    onClick = { viewModel.onEvent(ScriptUiEvent.StartPlacementTest) }
                )
            },
            dismissButton = {
                BabelButton(
                    label = "Keep drilling",
                    onClick = { viewModel.onEvent(ScriptUiEvent.DismissPlacementTest) },
                    tone = BabelButtonTone.Outline
                )
            }
        )
    }
}

@Composable
private fun Header(
    state: ScriptUiState,
    speechRate: Float,
    onRateChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TAB 02 · SCRIPT",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.redPenAccent
            )
            BabelBadge(text = "${state.totalKana} KANA", tone = BabelBadgeTone.Tier)
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "Kana Super Identifier",
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary,
            modifier = Modifier.printedTextInk(),
        )
        Text(
            text = "Stroke, sound, and shape — one row at a time.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        SpeechRateToggle(rate = speechRate, onRateChange = onRateChange)
    }
}

@Composable
private fun StrokeDrillCard(
    state: ScriptUiState,
    onStrokeDrawn: (List<com.dailybabel.android.ui.components.StrokePoint>) -> Unit,
    onAdvanceStage: () -> Unit
) {
    BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = state.selection.rowLabel,
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary
                )
                Text(
                    text = state.selection.glyph,
                    style = BabelTheme.typography.kanjiDisplay,
                    color = BabelTheme.colors.inkPrimary,
                    modifier = Modifier.printedTextInk(),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                BabelBadge(text = state.selection.script.label, tone = BabelBadgeTone.Section)
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                BabelBadge(text = state.stageLabel, tone = BabelBadgeTone.Neutral)
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .paperSheet(PaperElevationLevel.Recessed)
        ) {
            CircleDragStrokeCanvas(
                strokes = state.drillStrokes,
                stage = state.stage,
                completedStrokes = state.completedStrokes,
                onStrokeDrawn = onStrokeDrawn
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = state.stageHint,
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )

        state.lastStrokeAccepted?.let { accepted ->
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Row(
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BabelBadge(
                    text = if (accepted) "Stroke logged" else "Stroke incomplete",
                    tone = if (accepted) BabelBadgeTone.Published else BabelBadgeTone.Error
                )
                StampOverlaySlot(
                    isVisible = accepted,
                    labelJa = "記録済",
                    labelEn = "LOGGED",
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))
        BabelButton(
            label = "Advance mastery stage",
            onClick = onAdvanceStage,
            tone = BabelButtonTone.Outline,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun LookAlikeCard(
    state: ScriptUiState,
    onAnswer: (String) -> Unit,
    onNext: () -> Unit
) {
    val challenge = state.activeChallenge
    if (challenge == null) {
        BabelCard {
            Text(
                text = "LOOK-ALIKE DRILL",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.hintAmber
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = "No look-alike pairs are loaded yet. The drill appears once the " +
                    "kana corpus is available offline.",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        }
        return
    }

    BabelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LOOK-ALIKE DRILL",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.hintAmber
            )
            Text(
                text = "${state.activeChallengeIndex + 1} / ${state.challenges.size}",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary
            )
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = challenge.hint,
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.md)
        ) {
            LetterBlockTile(
                text = challenge.left,
                textStyle = BabelTheme.typography.kanjiDisplay,
                modifier = Modifier.weight(1f),
                isPlaced = state.lastAnswerCorrect != null && challenge.left == challenge.target,
                onClick = { onAnswer(challenge.left) }
            )
            LetterBlockTile(
                text = challenge.right,
                textStyle = BabelTheme.typography.kanjiDisplay,
                modifier = Modifier.weight(1f),
                isPlaced = state.lastAnswerCorrect != null && challenge.right == challenge.target,
                onClick = { onAnswer(challenge.right) }
            )
        }

        state.lastAnswerCorrect?.let { correct ->
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            Text(
                text = if (correct) {
                    "Correct. The visual cue matches the target."
                } else {
                    "Not quite. Read the cue again, then retry — no penalty."
                },
                style = BabelTheme.typography.microDiagnostic,
                color = if (correct) BabelTheme.colors.stampGreen else BabelTheme.colors.redPenAccent
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelButton(
            label = "Next pair",
            onClick = onNext,
            tone = BabelButtonTone.Outline,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun KanaGrid(
    state: ScriptUiState,
    onSelect: (String, KanaScript, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GOJŪON ROWS",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary
            )
            BabelBadge(text = "46 + 46", tone = BabelBadgeTone.Section)
        }

        state.rows.forEach { row ->
            BabelCard {
                Text(
                    text = "${row.label} · ${row.katakanaLabel}",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkSecondary
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs)
                ) {
                    row.hiragana.forEach { glyph ->
                        KanaCell(
                            glyph = glyph,
                            script = KanaScript.Hiragana,
                            rowLabel = row.label,
                            state = state,
                            onSelect = onSelect
                        )
                    }
                }

                Spacer(Modifier.height(BabelTheme.spacing.xs))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs)
                ) {
                    row.katakana.forEach { glyph ->
                        KanaCell(
                            glyph = glyph,
                            script = KanaScript.Katakana,
                            rowLabel = row.katakanaLabel,
                            state = state,
                            onSelect = onSelect
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KanaCell(
    glyph: String,
    script: KanaScript,
    rowLabel: String,
    state: ScriptUiState,
    onSelect: (String, KanaScript, String) -> Unit
) {
    val selected = state.selection.glyph == glyph && state.selection.script == script
    LetterBlockTile(
        text = glyph,
        textStyle = BabelTheme.typography.kanaTile,
        selected = selected,
        dense = true,
        onClick = { onSelect(glyph, script, rowLabel) }
    )
}

@Composable
private fun PlacementCard(
    state: ScriptUiState,
    onOpen: () -> Unit
) {
    BabelCard {
        Text(
            text = "PLACEMENT SKIP TEST",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.hintAmber
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = if (state.placementQueued) {
                "Placement test queued. Newspaper Issue #1 will unlock on completion."
            } else {
                "Already know your kana? Prove it once and unlock Newspaper Issue #1."
            },
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelButton(
            label = if (state.placementQueued) "Placement queued" else "Take placement test",
            onClick = onOpen,
            tone = BabelButtonTone.Outline,
            enabled = !state.placementQueued,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
