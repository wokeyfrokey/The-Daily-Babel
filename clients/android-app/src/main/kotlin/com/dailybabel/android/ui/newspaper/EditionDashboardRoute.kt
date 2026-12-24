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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.LocalEnglishVisible
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.newspaper.DeskMatSurface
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
import com.dailybabel.shared.domain.newspaper.NewsroomRole
import com.dailybabel.shared.presentation.newspaper.DeskTaskCard
import com.dailybabel.shared.presentation.newspaper.EditionSessionState

/**
 * Stage 1 — `EditionDashboardRoute` (spec 12 §2).
 *
 * Sticky masthead + 0–100 % bar above one card per newsroom desk. Each desk can
 * be opened, re-read, or left until later; only the last stamp unlocks
 * "Go to Press".
 */
@Composable
fun EditionDashboardRoute(
    dashboard: EditionSessionState.Dashboard,
    statusMessage: String?,
    onBack: () -> Unit,
    onPlay: (Long) -> Unit,
    onGoToPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress by animateFloatAsState(
        targetValue = dashboard.percentComplete / 100f,
        animationSpec = BabelTheme.motion.progressFill,
        label = "editionProgress",
    )
    val supportTier = com.dailybabel.android.ui.components.LocalSupportTier.current
    var englishOpen by remember(supportTier) { mutableStateOf(supportTier.defaultHintOpen) }

    androidx.compose.runtime.CompositionLocalProvider(LocalEnglishVisible provides englishOpen) {
        DeskMatSurface(modifier = modifier) {
        PaperPageFrame(
            scrollable = false,
            topBar = {
                NewspaperTopBar(
                    eyebrow = "Edition Desk",
                    title = "Editorial Hub",
                    onBack = onBack,
                    backLabel = "← Back to Editions",
                )
            },
        footer = {
            BabelButton(
                label = if (dashboard.isReadyForPress) {
                    "Send to Press"
                } else {
                    "Stamp all ${dashboard.desks.size} desks to send to press"
                },
                onClick = onGoToPress,
                tone = if (dashboard.isReadyForPress) {
                    BabelButtonTone.Cta
                } else {
                    BabelButtonTone.Outline
                },
                enabled = dashboard.isReadyForPress,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
        ) {
            stickyHeader(key = "masthead") {
                Column(modifier = Modifier.background(BabelTheme.colors.paperBase)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BabelBadge(text = dashboard.edition.jlptLevel, tone = BabelBadgeTone.Tier)
                        BabelBadge(
                            text = sceneBadgeLabel(dashboard.edition.sceneBadgeId),
                            tone = BabelBadgeTone.Section,
                        )
                        if (dashboard.edition.isBenchmarkTest) {
                            BabelBadge(text = "力だめし", tone = BabelBadgeTone.Hint)
                        }
                        StampOverlaySlot(
                            isVisible = dashboard.isReadyForPress,
                            labelJa = "活版の時間",
                            labelEn = "READY",
                        )
                    }
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    FuriganaRubyText(
                        markup = dashboard.edition.titleTarget,
                        policy = RubyPolicy.All,
                        baseStyle = BabelTheme.typography.masthead,
                        modifier = Modifier.printedTextInk(),
                    )
                    Text(
                        text = "No. ${dashboard.edition.editionNumber}",
                        style = BabelTheme.typography.stampLabel,
                        color = BabelTheme.colors.inkSecondary,
                    )

                    Spacer(Modifier.height(BabelTheme.spacing.sm))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(BabelTheme.spacing.progressBarHeight),
                        color = BabelTheme.colors.stampGreen,
                        trackColor = BabelTheme.colors.paperSubtle,
                    )
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = "SET ${dashboard.percentComplete}% · " +
                            "${dashboard.desks.count { it.completed }}/${dashboard.desks.size} desks proofed",
                        style = BabelTheme.typography.boardMeta,
                        color = BabelTheme.colors.inkSecondary,
                    )
                    statusMessage?.let { message ->
                        Spacer(Modifier.height(BabelTheme.spacing.xs))
                        Text(
                            text = message,
                            style = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.stampGreen,
                        )
                    }
                    ZeroEnglishHintDrawer(
                        expanded = englishOpen,
                        onToggle = { englishOpen = !englishOpen },
                        title = "Edition gloss",
                        body = dashboard.edition.titleGloss,
                        modifier = Modifier.padding(vertical = BabelTheme.spacing.xs),
                    )
                    BabelDivider(doubleRule = true)
                }
            }

            items(items = dashboard.desks, key = { it.blockId }) { desk ->
                DeskCard(desk = desk, onPlay = { onPlay(desk.blockId) })
            }
        }
        }
    }
    }
}

@Composable
private fun DeskCard(
    desk: DeskTaskCard,
    onPlay: () -> Unit,
) {
    BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = desk.role.titleJa,
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.redPenAccent,
                )
                Text(
                    text = deskLabel(desk.role),
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkPrimary,
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                // Spec 13: each desk speaks one short Japanese line.
                Text(
                    text = "「${desk.role.quipJa}」 ― ${desk.role.characterNameJa}",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
                if (LocalEnglishVisible.current) {
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = desk.role.titleEn,
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary,
                    )
                    Text(
                        text = desk.role.description,
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (desk.completed) {
                StampOverlaySlot(
                    isVisible = true,
                    labelJa = "校了",
                    labelEn = "DONE",
                )
            } else {
                BabelBadge(text = "DESK ${desk.blockOrder}", tone = BabelBadgeTone.Hint)
            }
            BabelButton(
                label = if (desk.completed) "Re-read" else "Start",
                onClick = onPlay,
                tone = if (desk.completed) BabelButtonTone.Outline else BabelButtonTone.Cta,
            )
        }
    }
}

/** Diegetic Japanese game title for a desk (audit DEF-12). */
private fun deskLabel(role: NewsroomRole): String = when (role) {
    NewsroomRole.NEWS_LIBRARIAN -> MinigameKind.MorningClipping.label
    NewsroomRole.COMPOSITOR -> MinigameKind.HeadlinePress.label
    NewsroomRole.GALLEY_PROOFREADER -> MinigameKind.KanjiMagnifier.label
    NewsroomRole.COPY_EDITOR -> MinigameKind.RedPen.label
    NewsroomRole.BEAT_REPORTER -> MinigameKind.QuoteVsColumn.label
    NewsroomRole.MANAGING_EDITOR -> MinigameKind.ReferenceLinker.label
}
