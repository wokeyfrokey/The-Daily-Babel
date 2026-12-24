@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.RubyHeadline
import com.dailybabel.android.ui.components.newspaper.DeskMatSurface
import com.dailybabel.android.ui.components.newspaper.EditionStackCard
import com.dailybabel.android.ui.components.newspaper.PaperElevationLevel
import com.dailybabel.android.ui.components.newspaper.PaperPageFrame
import com.dailybabel.android.ui.components.newspaper.StampOverlaySlot
import com.dailybabel.android.ui.components.newspaper.inkBlotDecoration
import com.dailybabel.android.ui.components.newspaper.paperSheet
import com.dailybabel.android.ui.components.newspaper.printedTextInk
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.presentation.newspaper.EditionSessionState
import org.koin.androidx.compose.koinViewModel

/**
 * Tab 3 — The Daily Babel (v5.0.0 hub-and-spoke).
 *
 * `EditionSelectorScreen -> EditionDashboardRoute -> MinigamePageRoute ->
 * DistributionGradingRoute` (spec 12 §2). The old single scrolling feed is
 * gone: every minigame owns a full-screen page, and the edition ends on a
 * diegetic Reader Grading recap.
 */
@Composable
fun NewspaperScreen(
    onInspectWord: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NewspaperViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val edition = state.activeEdition
    if (state.selectedEditionId == null || edition == null) {
        EditionSelectorRoute(
            state = state,
            onEvent = viewModel::onEvent,
            onSelectFilter = viewModel::selectJlptFilter,
            modifier = modifier,
        )
        return
    }

    when (val session = state.session) {
        EditionSessionState.Loading -> LoadingRoute(
            modifier = modifier,
        )

        is EditionSessionState.Dashboard -> EditionDashboardRoute(
            dashboard = session,
            statusMessage = state.statusMessage,
            onBack = { viewModel.onEvent(NewspaperUiEvent.CloseEdition) },
            onPlay = { blockId -> viewModel.onEvent(NewspaperUiEvent.StartBlock(blockId)) },
            onGoToPress = { viewModel.onEvent(NewspaperUiEvent.GoToPress) },
            modifier = modifier,
        )

        is EditionSessionState.ActiveMinigame -> MinigamePageRoute(
            edition = edition,
            active = session,
            onBack = { viewModel.onEvent(NewspaperUiEvent.CloseMinigame) },
            onSolved = { usedHint, wrongAttempts ->
                viewModel.onEvent(
                    NewspaperUiEvent.SolveBlock(session.block.blockId, usedHint, wrongAttempts),
                )
            },
            onInspectWord = onInspectWord,
            modifier = modifier,
        )

        is EditionSessionState.DistributionGrading -> DistributionGradingRoute(
            grading = session,
            onBackToDesk = { viewModel.onEvent(NewspaperUiEvent.ReturnToDashboard) },
            onGoToPress = { viewModel.onEvent(NewspaperUiEvent.GoToPress) },
            onNextEdition = { viewModel.onEvent(NewspaperUiEvent.CloseEdition) },
            onInspectWord = onInspectWord,
            modifier = modifier,
        )
    }
}

@Composable
private fun LoadingRoute(modifier: Modifier = Modifier) {
    DeskMatSurface(modifier = modifier) {
        PaperPageFrame {
            Text(
                text = "TYPE-SET · WARM-UP",
                style = BabelTheme.typography.boardMeta,
                color = BabelTheme.colors.inkSecondary,
            )
            Text(
                text = "Pulling today's desks off the press…",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary,
            )
        }
    }
}

@Composable
private fun EditionSelectorRoute(
    state: NewspaperUiState,
    onEvent: (NewspaperUiEvent) -> Unit,
    onSelectFilter: (JlptFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Tier filter label is navigation chrome: English-first.
    val tierLabel = when (val filter = state.selectedJlptFilter) {
        JlptFilter.All -> "All"
        else -> filter.label
    }
    var guideDismissed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var englishOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    DeskMatSurface(modifier = modifier) {
        PaperPageFrame(
            scrollable = false,
            header = { NewspaperHeader(japaneseVisible = englishOpen) },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
            ) {
                item(key = "tiers") {
                    TierFilter(
                        state = state,
                        onSelect = onSelectFilter,
                    )
                }

                if (!guideDismissed) {
                    item(key = "day1-guide") {
                        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Recessed)) {
                            Text(
                                text = "HOW TO PLAY · 6 NEWSROOM DESKS",
                                style = BabelTheme.typography.stampLabel,
                                color = BabelTheme.colors.hintAmber,
                            )
                            Spacer(Modifier.height(BabelTheme.spacing.xs))
                            Text(
                                text = "Pick an edition below to open its 6 newsroom desks. " +
                                    "Use あ for furigana, ? Hint for English glosses, and 0.75x/1.0x for audio.",
                                style = BabelTheme.typography.microDiagnostic,
                                color = BabelTheme.colors.inkSecondary,
                            )
                            Spacer(Modifier.height(BabelTheme.spacing.xs))
                            ZeroEnglishHintDrawer(
                                expanded = englishOpen,
                                onToggle = { englishOpen = !englishOpen },
                                title = "Edition Selector Guide",
                                body = "Filter by JLPT level (N5–N1) above, then tap any edition card to start.",
                            )
                            Spacer(Modifier.height(BabelTheme.spacing.xs))
                            BabelButton(
                                label = "Got it",
                                onClick = { guideDismissed = true },
                                tone = BabelButtonTone.Outline,
                            )
                        }
                    }
                }

                if (state.isLoadingCatalog) {
                    item(key = "catalog-loading") {
                        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Recessed)) {
                            Text(
                                text = "アーカイブを開いています…",
                                style = BabelTheme.typography.microDiagnostic,
                                color = BabelTheme.colors.inkSecondary,
                            )
                        }
                    }
                } else {
                    state.tierBenchmark?.let { benchmark ->
                        item(key = "benchmark-cta") {
                            BenchmarkCallout(
                                edition = benchmark,
                                onOpen = { onEvent(NewspaperUiEvent.OpenEdition(benchmark.editionId)) },
                            )
                        }
                    }

                    item(key = "editions-label") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$tierLabel Extra Editions",
                                style = BabelTheme.typography.boardMeta,
                                color = BabelTheme.colors.inkSecondary,
                            )
                            BabelBadge(
                                text = "${state.visibleEditions.size} readable",
                                tone = BabelBadgeTone.Section,
                            )
                        }
                    }

                    itemsIndexed(
                        items = state.visibleEditions,
                        key = { _, item -> item.editionId },
                    ) { index, item ->
                        val tilt = when (index % 3) {
                            1 -> BabelTheme.spacing.paperTiltSmallDeg
                            2 -> -BabelTheme.spacing.paperTiltSmallDeg
                            else -> 0f
                        }
                        EditionRow(
                            edition = item,
                            showTierBadge = state.selectedJlptFilter == JlptFilter.All,
                            stackRotationDegrees = tilt,
                            onOpen = { onEvent(NewspaperUiEvent.OpenEdition(item.editionId)) },
                        )
                    }

                    if (state.visibleEditions.isEmpty()) {
                        item(key = "empty-tier") {
                            BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Recessed)) {
                                Text(
                                    text = "まだ ${tierLabel} の号外は並んでいない。",
                                    style = BabelTheme.typography.microDiagnostic,
                                    color = BabelTheme.colors.inkSecondary,
                                )
                            }
                        }
                    }
                }

                item(key = "archive") {
                    ArchiveSection(
                        state = state,
                        onToggle = { onEvent(NewspaperUiEvent.ToggleArchive) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NewspaperHeader(japaneseVisible: Boolean = false) {
    Column(modifier = Modifier.inkBlotDecoration(seed = 3)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "3面 · 新聞",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.redPenAccent,
            )
            BabelBadge(text = "毎日刊", tone = BabelBadgeTone.Tier)
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "The Daily Babel",
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary,
            modifier = Modifier.printedTextInk(),
        )
        // Chrome-vs-Content (AGENTS §3): instruction chrome is English-first;
        // the diegetic Japanese line is a gated sub-line inside `? Hint`.
        Text(
            text = "Open today's edition, run the 6 desks, send it to the press.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary,
        )
        if (japaneseVisible) {
            Text(
                text = "号外をあけて、6つの机をまわし、輪転機へ送る。",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary,
            )
        }
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelDivider(doubleRule = true)
    }
}

/**
 * Newsprint tier chips (Milestone 7): `All` + `N5`–`N1`, each stamped with the
 * per-tier published/total completion counter.
 */
@Composable
private fun TierFilter(
    state: NewspaperUiState,
    onSelect: (JlptFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
    ) {
        val completionByTier = state.tierCompletion.associateBy { it.tier.name }
        JlptFilter.entries.forEach { filter ->
            val counter = if (filter == JlptFilter.All) {
                "${state.archivedEditions.size}/${state.editions.size}"
            } else {
                val tally = completionByTier[filter.name]
                "${tally?.published ?: 0}/${tally?.total ?: 0}"
            }
            JlptFilterChip(
                filter = filter,
                counter = counter,
                selected = filter == state.selectedJlptFilter,
                onClick = { onSelect(filter) },
            )
        }
    }
}

@Composable
private fun JlptFilterChip(
    filter: JlptFilter,
    counter: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    Surface(
        onClick = onClick,
        shape = BabelTheme.shapes.stamp,
        color = if (selected) colors.inkPrimary else colors.paperElevated,
        contentColor = if (selected) colors.paperBase else colors.inkSecondary,
        border = if (selected) {
            null
        } else {
            BorderStroke(spacing.hairline, colors.inkHairline)
        },
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = spacing.sm,
                vertical = spacing.xs,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = filter.label,
                style = BabelTheme.typography.stampLabel,
                color = if (selected) colors.paperBase else colors.inkPrimary,
            )
            Text(
                text = counter,
                style = BabelTheme.typography.stampLabel,
                color = if (selected) colors.paperBase else colors.inkSecondary,
            )
        }
    }
}

/** Benchmark skip-test row (spec 03 §Edition Selector): 認定テスト per tier. */
@Composable
private fun BenchmarkCallout(
    edition: NewspaperEdition,
    onOpen: () -> Unit,
) {
    BabelCard(
        onClick = onOpen,
        modifier = Modifier.paperSheet(PaperElevationLevel.Recessed),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BabelBadge(text = "認定テスト", tone = BabelBadgeTone.Hint)
                    BabelBadge(text = edition.tier.label, tone = BabelBadgeTone.Tier)
                }
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = "Pass this level and its editions skip straight to the press. Skipping is allowed.",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
            }
            BabelButton(
                label = "Try",
                onClick = onOpen,
                tone = BabelButtonTone.Cta,
            )
        }
    }
}

@Composable
private fun EditionRow(
    edition: NewspaperEdition,
    showTierBadge: Boolean,
    stackRotationDegrees: Float,
    onOpen: () -> Unit,
) {
    EditionStackCard(
        onClick = onOpen,
        stackRotationDegrees = stackRotationDegrees,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                ) {
                    if (showTierBadge) {
                        BabelBadge(text = edition.tier.label, tone = BabelBadgeTone.Tier)
                    }
                    BabelBadge(
                        text = sceneBadgeLabel(edition.sceneBadgeId),
                        tone = BabelBadgeTone.Section,
                    )
                    if (edition.isBenchmark) {
                        BabelBadge(text = "認定テスト", tone = BabelBadgeTone.Hint)
                    }
                    StampOverlaySlot(
                        isVisible = edition.isPublished,
                        labelJa = "発行済",
                        labelEn = "PUBLISHED",
                    )
                }
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = "No. ${edition.editionNumber}",
                    style = BabelTheme.typography.boardMeta,
                    color = BabelTheme.colors.inkSecondary,
                )
                RubyHeadline(
                    markup = edition.titleMarkup,
                    modifier = Modifier.printedTextInk(),
                )
            }
            BabelButton(
                label = if (edition.isPublished) "Re-read" else "Open",
                onClick = onOpen,
                tone = BabelButtonTone.Outline,
            )
        }
    }
}

@Composable
private fun ArchiveSection(
    state: NewspaperUiState,
    onToggle: () -> Unit,
) {
    BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Recessed)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NEWS ARCHIVE",
                    style = BabelTheme.typography.boardMeta,
                    color = BabelTheme.colors.inkSecondary,
                )
                Text(
                    text = "${state.archivedEditions.size} published",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkPrimary,
                )
            }
            BabelButton(
                label = if (state.archiveExpanded) "Close" else "Open",
                onClick = onToggle,
                tone = BabelButtonTone.Outline,
            )
        }

        if (state.archiveExpanded) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            state.archivedEditions.forEach { edition ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = BabelTheme.spacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${edition.tier.label} · No. ${edition.editionNumber} · ",
                            style = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.inkSecondary,
                        )
                        // UI-N5-02: archived titles keep their ruby where the data
                        // carries `[kanji|kana]` markup; markup-free titles render
                        // plain (never synthesized in UI).
                        FuriganaRubyText(
                            markup = edition.titleMarkup,
                            baseStyle = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.inkSecondary,
                        )
                    }
                    StampOverlaySlot(
                        isVisible = true,
                        labelJa = "発行済",
                        labelEn = "PUBLISHED",
                    )
                }
                BabelDivider()
            }
            if (state.archivedEditions.isEmpty()) {
                Text(
                    text = "まだ判をおした号はない。一号でも輪転に回せば、この棚がうまる。",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
            }
        }
    }
}
