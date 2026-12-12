package com.dailybabel.android.ui.newspaper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailybabel.android.ui.components.FuriganaMarkup
import com.dailybabel.android.ui.components.RubyHeadline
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
            onSolved = { usedHint ->
                viewModel.onEvent(
                    NewspaperUiEvent.SolveBlock(session.block.blockId, usedHint),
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
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BabelTheme.colors.paperBase)
            .padding(BabelTheme.spacing.md),
    ) {
        Spacer(Modifier.height(BabelTheme.spacing.lg))
        Text(
            text = "SETTING TYPE",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary,
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "Pulling today's desks from the press…",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary,
        )
    }
}

@Composable
private fun EditionSelectorRoute(
    state: NewspaperUiState,
    onEvent: (NewspaperUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BabelTheme.colors.paperBase)
            .padding(horizontal = BabelTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
    ) {
        item(key = "header") {
            NewspaperHeader()
        }

        item(key = "tiers") {
            TierFilter(
                selected = state.tier,
                onSelect = { onEvent(NewspaperUiEvent.SelectTier(it)) },
            )
        }

        if (state.isLoadingCatalog) {
            item(key = "catalog-loading") {
                BabelCard {
                    Text(
                        text = "Opening the archive…",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary,
                    )
                }
            }
        } else {
            item(key = "editions-label") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${state.tier.label} EDITIONS",
                        style = BabelTheme.typography.stampLabel,
                        color = BabelTheme.colors.inkSecondary,
                    )
                    BabelBadge(
                        text = "${state.visibleEditions.size} OPEN",
                        tone = BabelBadgeTone.Section,
                    )
                }
            }

            items(items = state.visibleEditions, key = { it.editionId }) { item ->
                EditionRow(
                    edition = item,
                    onOpen = { onEvent(NewspaperUiEvent.OpenEdition(item.editionId)) },
                )
            }

            if (state.visibleEditions.isEmpty()) {
                item(key = "empty-tier") {
                    BabelCard {
                        Text(
                            text = "No ${state.tier.label} editions are on the rack yet.",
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

@Composable
private fun NewspaperHeader() {
    Column(modifier = Modifier.padding(top = BabelTheme.spacing.lg)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "TAB 03 · NEWSPAPER",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.redPenAccent,
            )
            BabelBadge(text = "DAILY", tone = BabelBadgeTone.Tier)
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "The Daily Babel",
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary,
        )
        Text(
            text = "Open an edition, work the six desks, then send it to press.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary,
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelDivider(doubleRule = true)
    }
}

@Composable
private fun TierFilter(
    selected: JlptTier,
    onSelect: (JlptTier) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
    ) {
        JlptTier.entries.forEach { tier ->
            BabelButton(
                label = tier.label,
                onClick = { onSelect(tier) },
                tone = if (tier == selected) BabelButtonTone.Ink else BabelButtonTone.Outline,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun EditionRow(
    edition: NewspaperEdition,
    onOpen: () -> Unit,
) {
    BabelCard(onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BabelBadge(
                        text = sceneBadgeLabel(edition.sceneBadgeId),
                        tone = BabelBadgeTone.Section,
                    )
                    if (edition.isBenchmark) {
                        BabelBadge(text = "BENCHMARK", tone = BabelBadgeTone.Hint)
                    }
                    if (edition.isPublished) {
                        BabelBadge(text = "PUBLISHED", tone = BabelBadgeTone.Published)
                    }
                }
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = "No. ${edition.editionNumber}",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary,
                )
                RubyHeadline(markup = edition.titleMarkup)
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
    BabelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NEWSPAPER ARCHIVE",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary,
                )
                Text(
                    text = "${state.archivedEditions.size} published editions",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkPrimary,
                )
            }
            BabelButton(
                label = if (state.archiveExpanded) "Hide" else "View",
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
                    Text(
                        text = "${edition.tier.label} · No. ${edition.editionNumber} · " +
                            FuriganaMarkup.strip(edition.titleMarkup),
                        modifier = Modifier.weight(1f),
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary,
                    )
                    BabelBadge(text = "PUBLISHED", tone = BabelBadgeTone.Published)
                }
                BabelDivider()
            }
            if (state.archivedEditions.isEmpty()) {
                Text(
                    text = "No editions stamped yet. Send one to press to fill the shelf.",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
            }
        }
    }
}
