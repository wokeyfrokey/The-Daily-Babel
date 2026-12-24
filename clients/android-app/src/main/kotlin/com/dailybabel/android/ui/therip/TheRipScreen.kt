@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.dailybabel.android.ui.therip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import com.dailybabel.android.ui.components.CircleDragStrokeCanvas
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.LocalBlankedTarget
import com.dailybabel.android.ui.components.LocalEnglishVisible
import com.dailybabel.android.ui.components.RubyHeadline
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.SpeechRateToggle
import com.dailybabel.android.ui.components.WordAnatomySheet
import com.dailybabel.android.ui.components.newspaper.DeskMatSurface
import com.dailybabel.android.ui.components.newspaper.LetterBlockTile
import com.dailybabel.android.ui.components.newspaper.PaperElevationLevel
import com.dailybabel.android.ui.components.newspaper.PaperPageFrame
import com.dailybabel.android.ui.components.newspaper.StampOverlaySlot
import com.dailybabel.android.ui.components.newspaper.inkBlotDecoration
import com.dailybabel.android.ui.components.newspaper.paperSheet
import com.dailybabel.android.ui.components.newspaper.printedTextInk
import com.dailybabel.android.ui.components.stratumLabelJa
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.platform.SpeechEngine
import org.koin.compose.koinInject

/**
 * Tab 4 — THE RIP (M3B/M4B).
 *
 * Mode toggle between the SM-2 due queue and the anytime offline lab; Tab A is
 * the mastery-fading stroke drawer, Tab B is contextual hiraganization followed by
 * edge-case meaning selection.
 */
@Composable
fun TheRipScreen(
    initialItemId: String? = null,
    modifier: Modifier = Modifier,
    viewModel: TheRipViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val item = state.currentItem
    val speechEngine: SpeechEngine = koinInject()
    val supportTier = com.dailybabel.android.ui.components.LocalSupportTier.current
    var speechRate by remember(supportTier) { mutableStateOf(supportTier.defaultSpeechRate) }

    LaunchedEffect(initialItemId, state.labItems) {
        viewModel.selectInitialItem(initialItemId)
    }

    CompositionLocalProvider(LocalEnglishVisible provides state.englishVisible) {
        DeskMatSurface(modifier = modifier) {
            PaperPageFrame(
                header = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Header(
                            state = state,
                            speechRate = speechRate,
                            onRateChange = { speechRate = it },
                            onToggleFurigana = { viewModel.onEvent(RipUiEvent.ToggleFurigana) }
                        )
                        Spacer(Modifier.height(BabelTheme.spacing.sm))
                        BabelDivider(doubleRule = true)
                    }
                },
            ) {
                ModeToggle(
                    mode = state.mode,
                    onSelect = { viewModel.onEvent(RipUiEvent.SelectMode(it)) }
                )

                if (state.mode == RipMode.OfflineLab) {
                    LabBrowser(
                        state = state,
                        onQuery = { viewModel.onEvent(RipUiEvent.SearchChanged(it)) },
                        onSelectItem = { viewModel.onEvent(RipUiEvent.SelectItem(it)) }
                    )
                }

                if (item == null) {
                    BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Recessed)) {
                        Text(
                            text = "THE RIP",
                            style = BabelTheme.typography.stampLabel,
                            color = BabelTheme.colors.inkSecondary
                        )
                        Spacer(Modifier.height(BabelTheme.spacing.xs))
                        Text(
                            text = "まだきりぬきはこの引き出しにない。よんだ字と、ひらいた漢字が、そのうちここにすべりこむ。",
                            style = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.inkSecondary
                        )
                    }
                } else {
                    ItemHeadline(
                        item = item,
                        showReading = state.furiganaEnabled &&
                            (state.tab != RipTab.Contextual || state.readingSolved == true),
                        onOpenAnatomy = { viewModel.onEvent(RipUiEvent.OpenAnatomy) }
                    )

                    TabToggle(
                        tab = state.tab,
                        onSelect = { viewModel.onEvent(RipUiEvent.SelectTab(it)) }
                    )

                    when (state.tab) {
                        RipTab.StrokeDrawer -> StrokeDrawerTab(
                            item = item,
                            completedStrokes = state.completedStrokes,
                            onStrokeDrawn = { viewModel.onEvent(RipUiEvent.SubmitStroke(it)) },
                            onWrongOrder = { viewModel.onEvent(RipUiEvent.StrokeOrderRejected) },
                            feedback = state.strokeFeedback
                        )

                        RipTab.Contextual -> ContextualTab(
                            state = state,
                            item = item,
                            onSelectTile = { viewModel.onEvent(RipUiEvent.SelectReadingTile(it)) },
                            onCheck = { viewModel.onEvent(RipUiEvent.CheckReading) },
                            onClear = { viewModel.onEvent(RipUiEvent.ClearReading) },
                            onSelectMeaning = { viewModel.onEvent(RipUiEvent.SelectMeaning(it)) },
                            onNext = { viewModel.onEvent(RipUiEvent.NextItem) },
                            onToggleFurigana = { viewModel.onEvent(RipUiEvent.ToggleFurigana) },
                            onToggleEnglish = { viewModel.onEvent(RipUiEvent.ToggleEnglish) },
                            onSpeak = { runCatching { speechEngine.speak(item.glyph, speechRate) } },
                        )
                    }
                }
            }
        }
    }

    if (state.showAnatomy && item != null) {
        WordAnatomySheet(
            anatomy = item.toAnatomy(),
            onDismissRequest = { viewModel.onEvent(RipUiEvent.CloseAnatomy) },
            onReplayAudio = {
                runCatching { speechEngine.speak(item.glyph, speechRate) }
            }
        )
    }
}

@Composable
private fun Header(
    state: RipUiState,
    speechRate: Float,
    onRateChange: (Float) -> Unit,
    onToggleFurigana: () -> Unit
) {
    Column(modifier = Modifier.inkBlotDecoration(seed = state.dueCount)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "4面 · THE RIP",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.redPenAccent
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Spec 11 §3.1: the `あ` Kanji Hint Toggle belongs in the top bar.
                BabelButton(
                    label = if (state.furiganaEnabled) "あ Ruby ON" else "あ Ruby",
                    onClick = onToggleFurigana,
                    tone = if (state.furiganaEnabled) {
                        BabelButtonTone.Ink
                    } else {
                        BabelButtonTone.Outline
                    }
                )
                BabelBadge(
                    text = "DUE: ${state.dueCount}",
                    tone = BabelBadgeTone.Tier
                )
            }
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "THE RIP",
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary,
            modifier = Modifier.printedTextInk(),
        )
        Text(
            text = "Clippings torn from your own reading — trace the strokes first, then read in context.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        SpeechRateToggle(rate = speechRate, onRateChange = onRateChange)
    }
}

@Composable
private fun ModeToggle(
    mode: RipMode,
    onSelect: (RipMode) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)
    ) {
        RipMode.entries.forEach { candidate ->
            BabelButton(
                label = candidate.label,
                onClick = { onSelect(candidate) },
                tone = if (candidate == mode) BabelButtonTone.Ink else BabelButtonTone.Outline,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TabToggle(
    tab: RipTab,
    onSelect: (RipTab) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)
    ) {
        RipTab.entries.forEach { candidate ->
            BabelButton(
                label = candidate.label,
                onClick = { onSelect(candidate) },
                tone = if (candidate == tab) BabelButtonTone.Stamp else BabelButtonTone.Outline,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LabBrowser(
    state: RipUiState,
    onQuery: (String) -> Unit,
    onSelectItem: (String) -> Unit
) {
    BabelCard {
        Text(
            text = "文字棚",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.hintAmber
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(text = "Search opened kanji") },
            textStyle = BabelTheme.typography.uiLabel
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        state.visibleLabItems.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = BabelTheme.spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = item.glyph,
                        style = BabelTheme.typography.headline,
                        color = BabelTheme.colors.inkPrimary
                    )
                    if (LocalEnglishVisible.current) {
                        Text(
                            text = item.gloss,
                            style = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.inkSecondary
                        )
                    }
                }
                BabelButton(
                    label = if (item.itemId == state.currentItemId) "Open" else "Inspect",
                    onClick = { onSelectItem(item.itemId) },
                    tone = BabelButtonTone.Outline
                )
            }
            BabelDivider()
        }

        if (state.visibleLabItems.isEmpty()) {
            Text(
                text = "その名まえの字は、まだこの字棚にない。",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        }
    }
}

@Composable
private fun ItemHeadline(
    item: RipItem,
    showReading: Boolean,
    onOpenAnatomy: () -> Unit
) {
    BabelCard(shape = BabelTheme.shapes.tornPaperShape) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.glyph,
                style = BabelTheme.typography.kanjiDisplay,
                color = BabelTheme.colors.inkPrimary,
                modifier = Modifier.printedTextInk(),
            )
            Column(horizontalAlignment = Alignment.End) {
                BabelBadge(
                    text = "Stage ${item.stage}",
                    tone = BabelBadgeTone.Section
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                BabelBadge(
                    text = stratumLabelJa(item.stratum),
                    tone = BabelBadgeTone.Neutral
                )
            }
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        if (LocalEnglishVisible.current) {
            Text(
                text = "${item.reading} · ${item.gloss}",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        } else if (showReading) {
            Text(
                text = "読み：${item.reading}",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        } else {
            // Spec 11 §2: a hidden reading is always explicit, never silent.
            Text(
                text = "Reading: [ ？ ] · use the あ toggle above to open ruby",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        }
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelButton(
            label = "Word Anatomy",
            onClick = onOpenAnatomy,
            tone = BabelButtonTone.Outline,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun StrokeDrawerTab(
    item: RipItem,
    completedStrokes: Int,
    onStrokeDrawn: (List<com.dailybabel.android.ui.components.StrokePoint>) -> Unit,
    onWrongOrder: () -> Unit,
    feedback: String?
) {
    BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
        Text(
            text = "A面 · 筆順なぞり",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        if (item.strokePaths.isEmpty()) {
            // No KanjiVG geometry for this snippet: never invent a motor pattern.
            Text(
                text = "この字の筆跡データは、まだ字棚にない。データがとどくまで、B面の文脈よみで復習しよう。",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
            return@BabelCard
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .paperSheet(PaperElevationLevel.Recessed)
        ) {
            CircleDragStrokeCanvas(
                strokes = item.strokePaths,
                stage = item.stage,
                completedStrokes = completedStrokes,
                onStrokeDrawn = onStrokeDrawn,
                onWrongOrder = onWrongOrder
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = when (item.stage) {
                1 -> "てこ入れ：見本の筆跡がまるごと見える。"
                2 -> "半てこ入れ：番号つきのはじめ丸だけ。"
                else -> "手なし：からっぽのマス。はっけい順をおもいだして。"
            },
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )

        feedback?.let {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = it,
                style = BabelTheme.typography.microDiagnostic,
                color = if (it.startsWith("一画記録") || it.startsWith("レビュー記録")) {
                    BabelTheme.colors.stampGreen
                } else {
                    BabelTheme.colors.redPenAccent
                }
            )
        }
    }
}

@Composable
private fun ContextualTab(
    state: RipUiState,
    item: RipItem,
    onSelectTile: (String) -> Unit,
    onCheck: () -> Unit,
    onClear: () -> Unit,
    onSelectMeaning: (String) -> Unit,
    onNext: () -> Unit,
    onToggleFurigana: () -> Unit,
    onToggleEnglish: () -> Unit,
    onSpeak: () -> Unit,
) {
    val rubyPolicy = RubyPolicy.forMasteryStage(
        stage = item.stage,
        furiganaEnabled = state.furiganaEnabled
    )

    BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "B面 · 文脈よみ",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BabelButton(
                    label = "Listen",
                    onClick = onSpeak,
                    tone = BabelButtonTone.Listen,
                )
                // Spec 11 `あ` toggle: revealing faded ruby is a hint (DEF-13/14).
                BabelButton(
                    label = if (state.furiganaEnabled) "〔 あ 〕" else "〔 ＿ 〕",
                    onClick = onToggleFurigana,
                    tone = if (state.furiganaEnabled) {
                        BabelButtonTone.Ink
                    } else {
                        BabelButtonTone.Outline
                    }
                )
                // Chrome-only English gate: meaning options stay hidden by default.
                BabelButton(
                    label = if (state.englishVisible) "? Close" else "? Hint",
                    onClick = onToggleEnglish,
                    tone = if (state.englishVisible) {
                        BabelButtonTone.Ink
                    } else {
                        BabelButtonTone.Outline
                    }
                )
            }
        }
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        // The target jukugo is the puzzle: its reading stays `[ ？ ]` in the
        // clipping and the headline until the learner assembles it (spec 11).
        CompositionLocalProvider(LocalBlankedTarget provides item.glyph) {
            FuriganaRubyText(
                markup = item.clipMarkup,
                policy = rubyPolicy,
                baseStyle = BabelTheme.typography.articleBody,
                modifier = Modifier.printedTextInk(),
            )

            Spacer(Modifier.height(BabelTheme.spacing.md))
            RubyHeadline(
                markup = item.targetMarkup,
                policy = rubyPolicy,
                modifier = Modifier.printedTextInk(),
            )
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        Text(
            text = "① Assemble the reading used in this clipping from the word tiles",
            style = BabelTheme.typography.uiLabel,
            color = BabelTheme.colors.inkPrimary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        // Spec 12 §3: never fake a choice. One tile is not a puzzle, so the tab
        // says so and sends the learner back to the stroke drawer instead.
        if (item.readingTiles.size < 2) {
            Text(
                text = "このきりぬきには、よみの選択肢がまだ台帳にない。A面の筆順なぞりで復習しよう。",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
            return@BabelCard
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)) {
            item.readingTiles.forEach { tile ->
                LetterBlockTile(
                    text = tile,
                    enabled = state.readingSolved != true,
                    onClick = { onSelectTile(tile) }
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        Text(
            text = state.assembledReading.joinToString("").ifBlank { "—" },
            style = BabelTheme.typography.headline,
            color = BabelTheme.colors.inkPrimary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)
        ) {
            BabelButton(
                label = "Check Reading",
                onClick = onCheck,
                tone = BabelButtonTone.Cta,
                enabled = state.assembledReading.isNotEmpty() && state.readingSolved != true,
                modifier = Modifier.weight(1f)
            )
            BabelButton(
                label = "Clear",
                onClick = onClear,
                tone = BabelButtonTone.Outline,
                enabled = state.assembledReading.isNotEmpty() && state.readingSolved != true,
                modifier = Modifier.weight(1f)
            )
        }

        state.readingSolved?.let { solved ->
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = if (solved) {
                    "ぴったりの読み。この文脈がほしがる意味をえらんで。"
                } else {
                    "その読みはほかの文脈のもの。おんよみ・くんよみをゆりもどして。"
                },
                style = BabelTheme.typography.microDiagnostic,
                color = if (solved) BabelTheme.colors.stampGreen else BabelTheme.colors.redPenAccent
            )
        }

        if (state.readingSolved == true) {
            Spacer(Modifier.height(BabelTheme.spacing.md))
            BabelDivider()
            Spacer(Modifier.height(BabelTheme.spacing.md))
            Text(
                text = "② Choose the meaning this context demands",
                style = BabelTheme.typography.uiLabel,
                color = BabelTheme.colors.inkPrimary
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))

            // The meaning options are English glosses: strictly opt-in behind
            // the `? Hint` drawer (Chrome vs. Content rule).
            if (LocalEnglishVisible.current) {
                item.meaningOptions.forEach { option ->
                    BabelButton(
                        label = option,
                        onClick = { onSelectMeaning(option) },
                        tone = if (state.meaningSolved == true && option == item.correctMeaning) {
                            BabelButtonTone.Stamp
                        } else {
                            BabelButtonTone.Outline
                        },
                        enabled = state.meaningSolved != true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = BabelTheme.spacing.xs)
                    )
                }

                state.meaningSolved?.let { solved ->
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = if (solved) {
                            "かちきまった。きりぬきはアーカイブにゆける。"
                        } else {
                            "このいみではない。きりぬきは読みをひとつに絞っている。"
                        },
                        style = BabelTheme.typography.microDiagnostic,
                        color = if (solved) BabelTheme.colors.stampGreen else BabelTheme.colors.redPenAccent
                    )
                }
            } else {
                Text(
                    text = "Meaning options open behind \"? Hint\" — try recalling the meaning in your own words first.",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary
                )
            }
        }

        if (state.meaningSolved == true) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            StampOverlaySlot(
                isVisible = true,
                labelJa = "習得済",
                labelEn = "MASTERED",
            )
            Spacer(Modifier.height(BabelTheme.spacing.md))
            BabelButton(
                label = "Next Clipping",
                onClick = onNext,
                tone = BabelButtonTone.Stamp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}


