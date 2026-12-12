package com.dailybabel.android.ui.home

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailybabel.android.ui.components.RubyHeadline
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
 * Tab 1 — Home / Daily Desk (M3).
 *
 * A broadsheet front page: today's edition card, the due-review summary, and
 * the optional placement benchmark. Day-1 audio readiness is probed once and,
 * when the Japanese voice pack is missing, surfaced as a NON-BLOCKING dialog
 * with an explicit opt-out.
 */
@Composable
fun HomeScreen(
    onOpenEdition: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val speechEngine: SpeechEngine = koinInject()

    LaunchedEffect(Unit) {
        if (state.ttsAvailability == TtsAvailability.Unchecked) {
            val available = runCatching { speechEngine.isJapaneseAvailable() }
                .getOrDefault(false)
            viewModel.onEvent(HomeUiEvent.ReportTtsAvailability(available))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = BabelTheme.spacing.md, vertical = BabelTheme.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.md)
    ) {
        Masthead(state = state)

        BabelCard {
            Text(
                text = "TODAY'S DESK",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.redPenAccent
            )
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            RubyHeadline(markup = state.deskHeadlineMarkup)
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            Text(
                text = state.deskStandfirst,
                style = BabelTheme.typography.articleBody,
                color = BabelTheme.colors.inkSecondary
            )
            Spacer(Modifier.height(BabelTheme.spacing.md))
            BabelButton(
                label = "Open today's edition",
                onClick = {
                    viewModel.onEvent(HomeUiEvent.StartDailyEdition)
                    onOpenEdition()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        DueQueueCard(
            state = state,
            onReview = { viewModel.onEvent(HomeUiEvent.OpenDueQueue) }
        )

        PlacementCard(
            state = state,
            onStart = { viewModel.onEvent(HomeUiEvent.StartPlacementBenchmark) }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${state.streakDays}-day desk streak",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
            Text(
                text = "First-try accuracy ${state.firstTryAccuracyPercent}%",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        }

        BabelDivider()
        Text(
            text = "THE DAILY BABEL · ALL THE JAPANESE THAT'S FIT TO PRINT",
            modifier = Modifier.fillMaxWidth(),
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary,
            textAlign = TextAlign.Center
        )
    }

    if (state.showTtsDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.onEvent(HomeUiEvent.TtsDialogDismissed) },
            containerColor = BabelTheme.colors.paperElevated,
            titleContentColor = BabelTheme.colors.inkPrimary,
            textContentColor = BabelTheme.colors.inkSecondary,
            title = { Text(text = "Japanese audio is not installed") },
            text = {
                Text(
                    text = "Readings still work silently. Install the offline Japanese " +
                        "voice data to hear native pronunciation, or continue without audio."
                )
            },
            confirmButton = {
                BabelButton(
                    label = "Install voice data",
                    onClick = {
                        viewModel.onEvent(HomeUiEvent.TtsInstallRequested)
                        runCatching {
                            context.startActivity(
                                Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                            )
                        }
                    },
                    tone = BabelButtonTone.Ink
                )
            },
            dismissButton = {
                BabelButton(
                    label = "Continue without audio",
                    onClick = { viewModel.onEvent(HomeUiEvent.ContinueWithoutAudio) },
                    tone = BabelButtonTone.Outline
                )
            }
        )
    }
}

@Composable
private fun Masthead(state: HomeUiState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MORNING EDITION · NO. ${state.editionNumber}",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary
            )
            BabelBadge(text = state.editionTier, tone = BabelBadgeTone.Tier)
        }

        BabelDivider(doubleRule = true)

        Text(
            text = "The Daily Babel",
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary,
            textAlign = TextAlign.Center
        )

        Text(
            text = "読める 新聞 · READ THE NEWS, LEARN THE LANGUAGE",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary,
            textAlign = TextAlign.Center
        )

        BabelDivider()
    }
}

@Composable
private fun DueQueueCard(
    state: HomeUiState,
    onReview: () -> Unit
) {
    BabelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "DUE IN THE QUEUE",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary
                )
                Text(
                    text = "${state.dueToday} cards",
                    style = BabelTheme.typography.headline,
                    color = BabelTheme.colors.inkPrimary
                )
            }
            BabelBadge(
                text = "SM-2",
                tone = BabelBadgeTone.Section
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        state.dueLanes.forEach { lane ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = BabelTheme.spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = lane.label,
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkSecondary
                )
                Text(
                    text = lane.count.toString(),
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkPrimary
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelButton(
            label = "Review due cards",
            onClick = onReview,
            tone = BabelButtonTone.Outline,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PlacementCard(
    state: HomeUiState,
    onStart: () -> Unit
) {
    BabelCard {
        Text(
            text = "PLACEMENT",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.hintAmber
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "Optional benchmark skip test",
            style = BabelTheme.typography.headline,
            color = BabelTheme.colors.inkPrimary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        Text(
            text = "Prove ${state.placementTierRange} comprehension once and unlock " +
                "the editions you already read comfortably.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.md))
        BabelButton(
            label = "Start placement test",
            onClick = onStart,
            tone = BabelButtonTone.Outline,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

