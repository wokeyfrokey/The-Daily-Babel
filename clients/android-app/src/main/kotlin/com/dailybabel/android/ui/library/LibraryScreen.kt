@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.dailybabel.android.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.SpeechRateToggle
import com.dailybabel.android.ui.components.newspaper.DeskMatSurface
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
import com.dailybabel.shared.platform.SpeechEngine

/**
 * Tab 5 — Library (M3B/M4B).
 *
 * Offline dictionary and grammar lookup, the published-edition archive,
 * the `data_sources_attribution` ledger (licenses.json mirror), and the global
 * furigana / audio toggles.
 */
@Composable
fun LibraryScreen(
    onInspectWord: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val rubyPolicy = if (state.furiganaEnabled) RubyPolicy.All else RubyPolicy.None
    val speechEngine: SpeechEngine = koinInject()
    var speechRate by remember(state.supportTier) { mutableStateOf(state.supportTier.defaultSpeechRate) }

    DeskMatSurface(modifier = modifier) {
        PaperPageFrame(
            header = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Header()
                    Spacer(Modifier.height(BabelTheme.spacing.sm))
                    BabelDivider(doubleRule = true)
                }
            },
            footer = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BabelDivider()
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = "Attribution ledger mirrors data_sources_attribution and assets/licenses.json.",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary
                    )
                }
            }
        ) {
            val context = androidx.compose.ui.platform.LocalContext.current
            PreferencesCard(
                state = state,
                speechRate = speechRate,
                onRateChange = { speechRate = it },
                onToggleFurigana = { viewModel.onEvent(LibraryUiEvent.ToggleFurigana) },
                onToggleTts = { viewModel.onEvent(LibraryUiEvent.ToggleTts) },
                onSelectSupportTier = { tier ->
                    com.dailybabel.android.ui.components.SupportTierStore.setTier(context, tier)
                    viewModel.onEvent(LibraryUiEvent.SelectSupportTier(tier))
                },
            )

            LicensesEntryRow(
                attributionCount = state.attributions.size,
                onOpen = { viewModel.onEvent(LibraryUiEvent.OpenLicensesSheet) }
            )

            // Devtools flavor only: panel registered via ContentProvider;
            // null in standard (offline-first) builds, rendering nothing.
            DevToolsBridge.panel?.let { panel ->
                Spacer(Modifier.height(BabelTheme.spacing.sm))
                panel()
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = { viewModel.onEvent(LibraryUiEvent.QueryChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(text = searchHint(state.scope)) },
                textStyle = BabelTheme.typography.uiLabel
            )

            ScopeFilter(
                selected = state.scope,
                onSelect = { viewModel.onEvent(LibraryUiEvent.SelectScope(it)) }
            )

            when (state.scope) {
                LibraryScope.Dictionary -> DictionaryResults(
                    entries = state.filteredDictionary,
                    rubyPolicy = rubyPolicy,
                    ttsEnabled = state.ttsEnabled,
                    onSpeak = { text ->
                        runCatching { speechEngine.speak(text, speechRate) }
                    },
                    onInspectWord = onInspectWord
                )

                LibraryScope.Grammar -> GrammarResults(entries = state.filteredGrammar)

                LibraryScope.Archive -> ArchiveResults(
                    entries = state.filteredArchive,
                    rubyPolicy = rubyPolicy
                )

                LibraryScope.Licenses -> AttributionResults(
                    state = state,
                    onToggle = { viewModel.onEvent(LibraryUiEvent.ToggleAttribution(it)) }
                )
            }
        }
    }

    if (state.isLicensesSheetOpen) {
        LicensesAttributionSheet(
            attributions = state.attributions,
            onDismiss = { viewModel.onEvent(LibraryUiEvent.DismissLicensesSheet) }
        )
    }
}

private fun searchHint(scope: LibraryScope): String = when (scope) {
    LibraryScope.Dictionary -> "Search reading or gloss"
    LibraryScope.Grammar -> "Search pattern or meaning"
    LibraryScope.Archive -> "Search tier or headline"
    LibraryScope.Licenses -> "Search dataset or license"
}

@Composable
private fun Header() {
    Column(modifier = Modifier.inkBlotDecoration(seed = 5)) {
        Text(
            text = "TAB 05 · LIBRARY",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.redPenAccent
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "The Archive",
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary,
            modifier = Modifier.printedTextInk(),
        )
        Text(
            text = "Everything you have read, everything you can look up, offline.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
    }
}

@Composable
private fun PreferencesCard(
    state: LibraryUiState,
    speechRate: Float,
    onRateChange: (Float) -> Unit,
    onToggleFurigana: () -> Unit,
    onToggleTts: () -> Unit,
    onSelectSupportTier: (com.dailybabel.android.ui.components.SupportTier) -> Unit,
) {
    BabelCard {
        Text(
            text = "READING PREFERENCES",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        Text(
            text = "Reading support tier",
            style = BabelTheme.typography.uiLabel,
            color = BabelTheme.colors.inkPrimary,
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
        ) {
            com.dailybabel.android.ui.components.SupportTier.entries.forEach { tier ->
                BabelButton(
                    label = tier.label,
                    onClick = { onSelectSupportTier(tier) },
                    tone = if (state.supportTier == tier) {
                        BabelButtonTone.Ink
                    } else {
                        BabelButtonTone.Outline
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = state.supportTier.description,
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary,
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Furigana ruby",
                style = BabelTheme.typography.uiLabel,
                color = BabelTheme.colors.inkPrimary
            )
            BabelButton(
                label = if (state.furiganaEnabled) "On" else "Off",
                onClick = onToggleFurigana,
                tone = if (state.furiganaEnabled) {
                    BabelButtonTone.Stamp
                } else {
                    BabelButtonTone.Outline
                }
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Japanese audio",
                style = BabelTheme.typography.uiLabel,
                color = BabelTheme.colors.inkPrimary
            )
            BabelButton(
                label = if (state.ttsEnabled) "On" else "Off",
                onClick = onToggleTts,
                tone = if (state.ttsEnabled) {
                    BabelButtonTone.Stamp
                } else {
                    BabelButtonTone.Outline
                }
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.xs))
        SpeechRateToggle(rate = speechRate, onRateChange = onRateChange)
    }
}

@Composable
private fun LicensesEntryRow(
    attributionCount: Int,
    onOpen: () -> Unit
) {
    BabelCard(onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Licenses & Credits",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkPrimary
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = "Open-source licenses & data attributions",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary
                )
            }
            BabelBadge(
                text = "$attributionCount entries",
                tone = BabelBadgeTone.Section
            )
        }
    }
}

@Composable
private fun ScopeFilter(
    selected: LibraryScope,
    onSelect: (LibraryScope) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs)
    ) {
        LibraryScope.entries.forEach { scope ->
            BabelButton(
                label = scope.label,
                onClick = { onSelect(scope) },
                tone = if (scope == selected) BabelButtonTone.Ink else BabelButtonTone.Outline
            )
        }
    }
}

@Composable
private fun DictionaryResults(
    entries: List<DictionaryEntry>,
    rubyPolicy: RubyPolicy,
    ttsEnabled: Boolean,
    onSpeak: (String) -> Unit,
    onInspectWord: (String) -> Unit
) {
    if (entries.isEmpty()) {
        EmptyResult("No dictionary entry matches that search.")
        return
    }
    entries.forEach { entry ->
        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FuriganaRubyText(
                        markup = entry.headwordMarkup,
                        policy = rubyPolicy,
                        baseStyle = BabelTheme.typography.headline,
                        modifier = Modifier.printedTextInk(),
                    )
                    Text(
                        text = "${entry.reading} · ${entry.posTag}",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BabelButton(
                        label = "Listen",
                        onClick = { onSpeak(entry.reading) },
                        enabled = ttsEnabled,
                        tone = BabelButtonTone.Outline
                    )
                    BabelButton(
                        label = "Study",
                        onClick = { onInspectWord(entry.wordId) },
                        tone = BabelButtonTone.Outline
                    )
                }
            }
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = entry.gloss,
                style = BabelTheme.typography.articleBody,
                color = BabelTheme.colors.inkPrimary
            )
        }
    }
}

@Composable
private fun GrammarResults(entries: List<GrammarEntry>) {
    if (entries.isEmpty()) {
        EmptyResult("No grammar pattern matches that search.")
        return
    }
    entries.forEach { entry ->
        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.pattern,
                    style = BabelTheme.typography.headline,
                    color = BabelTheme.colors.inkPrimary,
                    modifier = Modifier.printedTextInk(),
                )
                BabelBadge(text = entry.grammarId, tone = BabelBadgeTone.Section)
            }
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = entry.meaning,
                style = BabelTheme.typography.articleBody,
                color = BabelTheme.colors.inkPrimary
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = "${entry.register} · ${entry.citation}",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        }
    }
}

@Composable
private fun ArchiveResults(
    entries: List<ArchivedEdition>,
    rubyPolicy: RubyPolicy
) {
    if (entries.isEmpty()) {
        EmptyResult("Nothing on the shelf matches that search.")
        return
    }
    entries.forEach { edition ->
        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${edition.tier} · No. ${edition.editionNumber}",
                        style = BabelTheme.typography.stampLabel,
                        color = BabelTheme.colors.inkSecondary
                    )
                    FuriganaRubyText(
                        markup = edition.title,
                        policy = rubyPolicy,
                        baseStyle = BabelTheme.typography.headline,
                        modifier = Modifier.printedTextInk(),
                    )
                }
                if (edition.published) {
                    StampOverlaySlot(
                        isVisible = true,
                        labelJa = "発行済",
                        labelEn = "PUBLISHED",
                    )
                } else {
                    BabelBadge(
                        text = "DRAFT",
                        tone = BabelBadgeTone.Neutral
                    )
                }
            }
        }
    }
}

@Composable
private fun AttributionResults(
    state: LibraryUiState,
    onToggle: (String) -> Unit
) {
    state.attributions.forEach { attribution ->
        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Recessed)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(attribution.sourceId) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = attribution.datasetName,
                        style = BabelTheme.typography.uiLabel,
                        color = BabelTheme.colors.inkPrimary
                    )
                    BabelBadge(
                        text = attribution.licenseSpdx,
                        tone = BabelBadgeTone.Section
                    )
                }

                if (state.expandedAttributionId == attribution.sourceId) {
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = attribution.attributionText,
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary
                    )
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = "${attribution.sourceUrl} · retrieved ${attribution.retrievedDate}",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary
                    )
                } else {
                    Text(
                        text = "Tap for attribution and source URL",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkHairline
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyResult(message: String) {
    Text(
        text = message,
        style = BabelTheme.typography.microDiagnostic,
        color = BabelTheme.colors.inkSecondary
    )
}
