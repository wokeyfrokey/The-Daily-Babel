@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.dailybabel.android.ui.therip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import com.dailybabel.android.ui.components.CircleDragStrokeCanvas
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.RubyHeadline
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.WordAnatomySheet
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.components.primitives.BabelWordTile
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

    LaunchedEffect(initialItemId, state.labItems) {
        viewModel.selectInitialItem(initialItemId)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = BabelTheme.spacing.md, vertical = BabelTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.md)
    ) {
        Header(state = state)
        BabelDivider(doubleRule = true)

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
            BabelCard {
                Text(
                    text = "THE RIP",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = "No clippings are in the drawer yet. Due words and unlocked " +
                        "characters appear here as soon as the offline corpus is ready.",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary
                )
            }
        } else {
            ItemHeadline(
                item = item,
                onOpenAnatomy = { viewModel.onEvent(RipUiEvent.OpenAnatomy) }
            )

            TabToggle(
                tab = state.tab,
                onSelect = { viewModel.onEvent(RipUiEvent.SelectTab(it)) }
            )

            when (state.tab) {
                RipTab.StrokeDrawer -> StrokeDrawerTab(
                    item = item,
                    onStrokeDrawn = { viewModel.onEvent(RipUiEvent.SubmitStroke(it)) },
                    feedback = state.strokeFeedback
                )

                RipTab.Contextual -> ContextualTab(
                    state = state,
                    item = item,
                    onSelectTile = { viewModel.onEvent(RipUiEvent.SelectReadingTile(it)) },
                    onCheck = { viewModel.onEvent(RipUiEvent.CheckReading) },
                    onClear = { viewModel.onEvent(RipUiEvent.ClearReading) },
                    onSelectMeaning = { viewModel.onEvent(RipUiEvent.SelectMeaning(it)) },
                    onNext = { viewModel.onEvent(RipUiEvent.NextItem) }
                )
            }
        }
    }

    if (state.showAnatomy && item != null) {
        WordAnatomySheet(
            anatomy = item.toAnatomy(),
            onDismissRequest = { viewModel.onEvent(RipUiEvent.CloseAnatomy) },
            onReplayAudio = {
                runCatching { speechEngine.speak(item.glyph) }
            }
        )
    }
}

@Composable
private fun Header(state: RipUiState) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TAB 04 · THE RIP",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.redPenAccent
            )
            BabelBadge(
                text = "${state.dueCount} DUE",
                tone = BabelBadgeTone.Tier
            )
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "THE RIP",
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary
        )
        Text(
            text = "Clippings torn from your own reading. Draw the stroke, then read the context.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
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
            text = "OFFLINE LAB",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.hintAmber
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(text = "Search unlocked kanji") },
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
                    Text(
                        text = item.gloss,
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary
                    )
                }
                BabelButton(
                    label = if (item.itemId == state.currentItemId) "Open" else "Study",
                    onClick = { onSelectItem(item.itemId) },
                    tone = BabelButtonTone.Outline
                )
            }
            BabelDivider()
        }

        if (state.visibleLabItems.isEmpty()) {
            Text(
                text = "No unlocked character matches that search yet.",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        }
    }
}

@Composable
private fun ItemHeadline(
    item: RipItem,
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
                color = BabelTheme.colors.inkPrimary
            )
            Column(horizontalAlignment = Alignment.End) {
                BabelBadge(
                    text = "Stage ${item.stage}",
                    tone = BabelBadgeTone.Section
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                BabelBadge(
                    text = item.stratum.label,
                    tone = BabelBadgeTone.Neutral
                )
            }
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "${item.reading} · ${item.gloss}",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelButton(
            label = "Word anatomy",
            onClick = onOpenAnatomy,
            tone = BabelButtonTone.Outline,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun StrokeDrawerTab(
    item: RipItem,
    onStrokeDrawn: (List<com.dailybabel.android.ui.components.StrokePoint>) -> Unit,
    feedback: String?
) {
    BabelCard {
        Text(
            text = "TAB A · STROKE DRAWER",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        CircleDragStrokeCanvas(
            strokes = item.strokePaths,
            stage = item.stage,
            onStrokeDrawn = onStrokeDrawn
        )

        Text(
            text = when (item.stage) {
                1 -> "Guided: the full ghost path is visible."
                2 -> "Semi-scaffolded: only numbered start circles remain."
                else -> "Blind mastery: blank grid, recall the order."
            },
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )

        feedback?.let {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = it,
                style = BabelTheme.typography.microDiagnostic,
                color = if (it.startsWith("Stroke logged")) {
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
    onNext: () -> Unit
) {
    val rubyPolicy = RubyPolicy.forMasteryStage(
        stage = item.stage,
        furiganaEnabled = state.furiganaEnabled
    )

    BabelCard {
        Text(
            text = "TAB B · CONTEXTUAL READING",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        FuriganaRubyText(
            markup = item.clipMarkup,
            policy = rubyPolicy,
            baseStyle = BabelTheme.typography.articleBody
        )

        Spacer(Modifier.height(BabelTheme.spacing.md))
        RubyHeadline(markup = item.targetMarkup, policy = rubyPolicy)
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        Text(
            text = "STEP 1 · Assemble the reading used in this clipping",
            style = BabelTheme.typography.uiLabel,
            color = BabelTheme.colors.inkPrimary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)) {
            item.readingTiles.forEach { tile ->
                BabelWordTile(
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
                label = "Check reading",
                onClick = onCheck,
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
                    "Correct reading. Now pick the meaning this context demands."
                } else {
                    "That reading belongs to another context. Try the other on/kun reading."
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
                text = "STEP 2 · Choose the context-specific meaning",
                style = BabelTheme.typography.uiLabel,
                color = BabelTheme.colors.inkPrimary
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))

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
                        "Locked in. This clipping is ready for the archive."
                    } else {
                        "Not this sense. The clipping narrows it to one reading."
                    },
                    style = BabelTheme.typography.microDiagnostic,
                    color = if (solved) BabelTheme.colors.stampGreen else BabelTheme.colors.redPenAccent
                )
            }
        }

        if (state.meaningSolved == true) {
            Spacer(Modifier.height(BabelTheme.spacing.md))
            BabelButton(
                label = "Next clipping",
                onClick = onNext,
                tone = BabelButtonTone.Stamp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

