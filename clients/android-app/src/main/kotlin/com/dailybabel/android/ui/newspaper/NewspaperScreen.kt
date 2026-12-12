@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.dailybabel.android.ui.newspaper

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.newspaper.minigames.MinigameHost
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Tab 3 — The Daily Newspaper (M4B).
 *
 * Tier filter (N5–N1), edition selector, sticky masthead with task-driven
 * progress, and the six inline minigame plugins.
 */
@Composable
fun NewspaperScreen(
    onInspectWord: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NewspaperViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val progress by animateFloatAsState(
        targetValue = state.progressPercent / 100f,
        animationSpec = BabelTheme.motion.progressFill,
        label = "editionProgress"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(BabelTheme.colors.paperBase)
            .padding(horizontal = BabelTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)
    ) {
        item(key = "header") {
            NewspaperHeader()
        }

        item(key = "tiers") {
            TierFilter(
                selected = state.tier,
                onSelect = { viewModel.onEvent(NewspaperUiEvent.SelectTier(it)) }
            )
        }

        val edition = state.activeEdition
        if (edition != null) {
            stickyHeader(key = "masthead") {
                EditionMasthead(
                    edition = edition,
                    progress = progress,
                    progressPercent = state.progressPercent,
                    isPublished = state.isPublished(edition.editionId),
                    solvedMessage = state.lastSolvedMessage,
                    onClose = { viewModel.onEvent(NewspaperUiEvent.CloseEdition) }
                )
            }

            if (state.blocks.isEmpty()) {
                item(key = "edition-loading") {
                    BabelCard {
                        Text(
                            text = "SETTING TYPE",
                            style = BabelTheme.typography.stampLabel,
                            color = BabelTheme.colors.inkSecondary
                        )
                        Spacer(Modifier.height(BabelTheme.spacing.xs))
                        Text(
                            text = "Pulling today's columns from the press. Blocks appear " +
                                "here as soon as they are typeset.",
                            style = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.inkSecondary
                        )
                    }
                }
            } else {
                items(
                    items = state.blocks,
                    key = { it.blockId }
                ) { block ->
                    MinigameHost(
                        block = block,
                        onSolved = { viewModel.onEvent(NewspaperUiEvent.SolveBlock(it)) },
                        onInspectWord = onInspectWord,
                        modifier = Modifier.padding(bottom = BabelTheme.spacing.sm)
                    )
                }

                item(key = "edition-footer") {
                    EditionFooter(
                        progressPercent = state.progressPercent,
                        isPublished = state.isPublished(edition.editionId)
                    )
                }
            }
        } else {
            item(key = "editions-label") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.tier.label} EDITIONS",
                        style = BabelTheme.typography.stampLabel,
                        color = BabelTheme.colors.inkSecondary
                    )
                    BabelBadge(
                        text = "${state.visibleEditions.size} OPEN",
                        tone = BabelBadgeTone.Section
                    )
                }
            }

            items(
                items = state.visibleEditions,
                key = { it.editionId }
            ) { item ->
                EditionRow(
                    edition = item,
                    isPublished = state.isPublished(item.editionId),
                    onOpen = { viewModel.onEvent(NewspaperUiEvent.OpenEdition(item.editionId)) }
                )
            }
        }

        item(key = "archive") {
            ArchiveSection(
                state = state,
                onToggle = { viewModel.onEvent(NewspaperUiEvent.ToggleArchive) }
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TAB 03 · NEWSPAPER",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.redPenAccent
            )
            BabelBadge(text = "DAILY", tone = BabelBadgeTone.Tier)
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "The Daily Newspaper",
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary
        )
        Text(
            text = "Read the edition in order. Every solved block inks the progress bar.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelDivider(doubleRule = true)
    }
}

@Composable
private fun TierFilter(
    selected: JlptTier,
    onSelect: (JlptTier) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs)
    ) {
        JlptTier.entries.forEach { tier ->
            BabelButton(
                label = tier.label,
                onClick = { onSelect(tier) },
                tone = if (tier == selected) BabelButtonTone.Ink else BabelButtonTone.Outline,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EditionMasthead(
    edition: NewspaperEdition,
    progress: Float,
    progressPercent: Int,
    isPublished: Boolean,
    solvedMessage: String?,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = BabelTheme.colors.paperBase
    ) {
        Column(modifier = Modifier.padding(vertical = BabelTheme.spacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BabelBadge(text = edition.tier.label, tone = BabelBadgeTone.Tier)
                        BabelBadge(text = edition.section, tone = BabelBadgeTone.Section)
                        if (edition.isBenchmark) {
                            BabelBadge(text = "BENCHMARK", tone = BabelBadgeTone.Hint)
                        }
                        if (isPublished) {
                            BabelBadge(text = "PUBLISHED", tone = BabelBadgeTone.Published)
                        }
                    }
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = "No. ${edition.editionNumber} · ${edition.gloss}",
                        style = BabelTheme.typography.uiLabel,
                        color = BabelTheme.colors.inkPrimary
                    )
                }
                BabelButton(
                    label = "Close",
                    onClick = onClose,
                    tone = BabelButtonTone.Outline
                )
            }

            Spacer(Modifier.height(BabelTheme.spacing.sm))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BabelTheme.spacing.progressBarHeight),
                color = BabelTheme.colors.stampGreen,
                trackColor = BabelTheme.colors.paperSubtle
            )

            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = "$progressPercent% complete · task-driven auto-save",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary
            )

            solvedMessage?.let { message ->
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = message,
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.stampGreen
                )
            }

            BabelDivider()
        }
    }
}

@Composable
private fun EditionRow(
    edition: NewspaperEdition,
    isPublished: Boolean,
    onOpen: () -> Unit
) {
    BabelCard(onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BabelBadge(text = edition.section, tone = BabelBadgeTone.Section)
                    if (edition.isBenchmark) {
                        BabelBadge(text = "BENCHMARK", tone = BabelBadgeTone.Hint)
                    }
                    if (isPublished) {
                        BabelBadge(text = "PUBLISHED", tone = BabelBadgeTone.Published)
                    }
                }
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = "No. ${edition.editionNumber}",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary
                )
                Text(
                    text = edition.gloss,
                    style = BabelTheme.typography.headline,
                    color = BabelTheme.colors.inkPrimary
                )
            }
            BabelButton(
                label = if (isPublished) "Re-read" else "Open",
                onClick = onOpen,
                tone = BabelButtonTone.Outline
            )
        }
    }
}

@Composable
private fun EditionFooter(
    progressPercent: Int,
    isPublished: Boolean
) {
    Column(modifier = Modifier.padding(bottom = BabelTheme.spacing.md)) {
        BabelDivider(doubleRule = true)
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        if (isPublished) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                BabelBadge(text = "PUBLISHED · ARCHIVE READY", tone = BabelBadgeTone.Published)
            }
        } else {
            Text(
                text = "Keep going — $progressPercent% of the edition is set.",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        }
    }
}

@Composable
private fun ArchiveSection(
    state: NewspaperUiState,
    onToggle: () -> Unit
) {
    BabelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NEWSPAPER ARCHIVE",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary
                )
                Text(
                    text = "${state.archivedEditions.size} published editions",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkPrimary
                )
            }
            BabelButton(
                label = if (state.archiveExpanded) "Hide" else "View",
                onClick = onToggle,
                tone = BabelButtonTone.Outline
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
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${edition.tier.label} · No. ${edition.editionNumber} · ${edition.gloss}",
                        modifier = Modifier.weight(1f),
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary
                    )
                    BabelBadge(text = "PUBLISHED", tone = BabelBadgeTone.Published)
                }
                BabelDivider()
            }
            if (state.archivedEditions.isEmpty()) {
                Text(
                    text = "No editions stamped yet. Complete one to fill the shelf.",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary
                )
            }
        }
    }
}

