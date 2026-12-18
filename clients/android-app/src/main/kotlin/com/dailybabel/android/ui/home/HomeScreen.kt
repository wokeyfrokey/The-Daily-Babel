package com.dailybabel.android.ui.home

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import org.koin.androidx.compose.koinViewModel
import com.dailybabel.android.ui.components.RubyHeadline
import com.dailybabel.android.ui.components.newspaper.DeskMatSurface
import com.dailybabel.android.ui.components.newspaper.PaperElevationLevel
import com.dailybabel.android.ui.components.newspaper.PaperPageFrame
import com.dailybabel.android.ui.components.newspaper.StampOverlaySlot
import com.dailybabel.android.ui.components.newspaper.TypewriterTextSlot
import com.dailybabel.android.ui.components.newspaper.inkBlotDecoration
import com.dailybabel.android.ui.components.newspaper.paperSheet
import com.dailybabel.android.ui.components.newspaper.printedTextInk
import com.dailybabel.android.ui.components.slots.NewsprintHeaderSlot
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
    onOpenTheRip: () -> Unit = {},
    onOpenScript: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel()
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

    DeskMatSurface(modifier = modifier) {
        PaperPageFrame(
            header = { Masthead(state = state) },
            footer = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BabelDivider()
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = "THE DAILY BABEL · ALL THE JAPANESE THAT'S FIT TO PRINT",
                        modifier = Modifier.fillMaxWidth(),
                        style = BabelTheme.typography.stampLabel,
                        color = BabelTheme.colors.inkSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        ) {
        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
            Text(
                text = "TODAY'S DESK",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.redPenAccent
            )
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            RubyHeadline(
                markup = state.deskHeadlineMarkup,
                modifier = Modifier.printedTextInk(),
            )
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            TypewriterTextSlot(
                text = state.deskStandfirst,
                style = BabelTheme.typography.articleBody,
                color = BabelTheme.colors.inkSecondary,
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
            onReview = {
                viewModel.onEvent(HomeUiEvent.OpenDueQueue)
                onOpenTheRip()
            }
        )

        TierProgressCard(state = state)

        PlacementCard(
            state = state,
            onStart = {
                viewModel.onEvent(HomeUiEvent.StartPlacementBenchmark)
                onOpenScript()
            }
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
        }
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
    NewsprintHeaderSlot(
        modifier = Modifier
            .fillMaxWidth()
            .inkBlotDecoration(seed = state.editionNumber),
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
            textAlign = TextAlign.Center,
            modifier = Modifier.printedTextInk(),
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

/**
 * `N5`–`N1` desk ladder (Milestone 7): one completion bar per tier that the
 * local edition catalog actually carries.
 */
@Composable
private fun TierProgressCard(state: HomeUiState) {
    BabelCard {
        Text(
            text = "JLPT TIER PROGRESS",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.stampGreen
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        if (state.tierProgress.isEmpty()) {
            Text(
                text = "No tier data yet — read an edition and the ladder prints here.",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
        } else {
            state.tierProgress.forEach { progress ->
                TierProgressRow(progress = progress)
                Spacer(Modifier.height(BabelTheme.spacing.xs))
            }
        }
    }
}

@Composable
private fun TierProgressRow(progress: TierProgress) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val fraction by animateFloatAsState(
        targetValue = (progress.averagePercent / 100f).coerceIn(0f, 1f),
        animationSpec = BabelTheme.motion.progressFill,
        label = "deskTierProgress"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        BabelBadge(text = progress.tier, tone = BabelBadgeTone.Tier)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(spacing.progressBarHeight)
                .background(colors.paperSubtle, BabelTheme.shapes.stamp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(spacing.progressBarHeight)
                    .background(
                        if (progress.publishedEditions >= progress.totalEditions &&
                            progress.totalEditions > 0
                        ) {
                            colors.stampGreen
                        } else {
                            colors.hintAmber
                        }
                    )
            )
        }
        Text(
            text = "${progress.publishedEditions}/${progress.totalEditions} 号",
            style = BabelTheme.typography.uiLabel,
            color = colors.inkPrimary
        )
    }
}

@Composable
private fun PlacementCard(
    state: HomeUiState,
    onStart: () -> Unit
) {
    val nextReadableTier = state.tierProgress
        .firstOrNull { it.publishedEditions < it.totalEditions }
        ?.tier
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
        if (nextReadableTier != null) {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            BabelBadge(
                text = "Recommended start: $nextReadableTier",
                tone = BabelBadgeTone.Section
            )
        }
        Spacer(Modifier.height(BabelTheme.spacing.md))
        BabelButton(
            label = "Start placement test",
            onClick = onStart,
            tone = BabelButtonTone.Outline,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

