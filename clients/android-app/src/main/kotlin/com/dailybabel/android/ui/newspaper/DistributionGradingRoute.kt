package com.dailybabel.android.ui.newspaper

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.RubyHeadline
import com.dailybabel.android.ui.components.newspaper.DeskMatSurface
import com.dailybabel.android.ui.components.newspaper.PaperElevationLevel
import com.dailybabel.android.ui.components.newspaper.PaperPageFrame
import com.dailybabel.android.ui.components.newspaper.StampOverlaySlot
import com.dailybabel.android.ui.components.newspaper.TypewriterTextSlot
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
import com.dailybabel.shared.domain.telemetry.ErrorCategoryBreakdown
import com.dailybabel.shared.domain.telemetry.ReaderVerdictTier
import com.dailybabel.shared.presentation.newspaper.EditionSessionState

/**
 * Stage 3 — `DistributionGradingRoute` (spec 12 §2, spec 10 §2).
 *
 * Phase 1 stamps the edition into the archive (`is_distributed = 1`); Phase 2
 * shows the non-punitive Reader Grading verdict; Phase 3 groups the edition's
 * logged mistakes with one-tap remediation into THE RIP.
 */
@Composable
fun DistributionGradingRoute(
    grading: EditionSessionState.DistributionGrading,
    onBackToDesk: () -> Unit,
    onGoToPress: () -> Unit,
    onNextEdition: () -> Unit,
    onInspectWord: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = grading.summary
    val editor = NewsroomRole.MANAGING_EDITOR
    var englishOpen by remember(grading.edition.editionId) { mutableStateOf(false) }

    DeskMatSurface(modifier = modifier) {
        PaperPageFrame(
            topBar = {
                NewspaperTopBar(
                    eyebrow = "発行・編集評",
                    title = "輪転室",
                    onBack = onBackToDesk,
                    backLabel = "← Back to Hub",
                )
            },
            footer = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
                ) {
                    BabelButton(
                        label = "編集席にもどる",
                        onClick = onBackToDesk,
                        tone = BabelButtonTone.Outline,
                        modifier = Modifier.weight(1f),
                    )
                    BabelButton(
                        label = "つぎの号外へ",
                        onClick = onNextEdition,
                        tone = BabelButtonTone.Ink,
                        modifier = Modifier.weight(1f),
                    )
                }
            },
        ) {
            BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "号外 第 ${grading.edition.editionNumber} 版",
                            style = BabelTheme.typography.stampLabel,
                            color = BabelTheme.colors.inkSecondary,
                        )
                        RubyHeadline(
                            markup = grading.edition.titleTarget,
                            modifier = Modifier.printedTextInk(),
                        )
                    }
                    StampOverlaySlot(
                        isVisible = grading.isDistributed,
                        labelJa = "発行済",
                        labelEn = "PUBLISHED",
                        hapticOnStamp = true,
                    )
                }
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            if (grading.isDistributed) {
                Text(
                    text = "号外は輪転機を離れ、アーカイブ本棚に収まった。",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.stampGreen,
                )
                if (englishOpen) {
                    Text(
                        text = "Edition archived to the shelf.",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary,
                    )
                }
            } else {
                Text(
                    text = "すべての机が校了判をおした。レバーを下ろせば、あさっての分部が刷れる。",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
                Spacer(Modifier.height(BabelTheme.spacing.sm))
                BabelButton(
                    label = "輪転機を回す",
                    onClick = onGoToPress,
                    tone = BabelButtonTone.Ink,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (englishOpen) {
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Text(
                        text = "Run the press",
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.inkSecondary,
                    )
                }
            }
        }

        BabelDivider(doubleRule = true)

        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
            Text(
                text = "読者評",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary,
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = summary.readerVerdictTier.headlineJa,
                style = BabelTheme.typography.headline,
                color = BabelTheme.colors.inkPrimary,
                modifier = Modifier.printedTextInk(),
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            TypewriterTextSlot(
                text = summary.readerVerdictTier.editorNoteJa,
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary,
            )
            if (englishOpen) {
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = summary.readerVerdictTier.headline,
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
                Text(
                    text = summary.readerVerdictTier.editorNote,
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
            }
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
            ) {
                StatCell(
                    label = "一発校了",
                    value = "${summary.firstTryCleanCount}/${summary.totalBlocks}",
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    label = "ヘルプ",
                    value = summary.hintAssistedCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    label = "てごたえ",
                    value = "${(summary.firstTryAccuracy * 100).toInt()}%",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            BabelBadge(
                text = verdictStamp(summary.readerVerdictTier),
                tone = BabelBadgeTone.Section,
            )
        }

        // Spec 13: the Managing Editor signs the edition off in one Japanese
        // line; the English role gloss only appears behind the `?` drawer.
        BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Recessed)) {
            Text(
                text = "整理部長の筆",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary,
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = "「${editor.quipJa}」 ― ${editor.characterNameJa}",
                style = BabelTheme.typography.uiLabel,
                color = BabelTheme.colors.inkPrimary,
            )
            ZeroEnglishHintDrawer(
                expanded = englishOpen,
                onToggle = { englishOpen = !englishOpen },
                title = editor.titleEn,
                body = editor.description,
            )
        }

        if (summary.mistakeBreakdowns.isNotEmpty()) {
            BabelCard(modifier = Modifier.paperSheet(PaperElevationLevel.Elevated)) {
                Text(
                    text = "よくなかった箇所",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary,
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                summary.mistakeBreakdowns.forEach { breakdown ->
                    BreakdownRow(
                        breakdown = breakdown,
                        role = deskForCategory(breakdown.category),
                    )
                }
                if (summary.suggestsRipReview) {
                    Spacer(Modifier.height(BabelTheme.spacing.sm))
                    val target = summary.mistakeBreakdowns
                        .firstOrNull { it.category == "hiraganization" || it.category == "stroke_order" }
                        ?.sampleItemRefIds
                        ?.firstOrNull()
                    BabelButton(
                        label = "このかんじを THE RIP でてらす",
                        onClick = { if (target != null) onInspectWord(target) },
                        tone = BabelButtonTone.Outline,
                        enabled = target != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary,
        )
        Text(
            text = value,
            style = BabelTheme.typography.uiLabel,
            color = BabelTheme.colors.inkPrimary,
        )
    }
}

@Composable
private fun BreakdownRow(
    breakdown: ErrorCategoryBreakdown,
    role: NewsroomRole,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = BabelTheme.spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = categoryLabel(breakdown.category),
                style = BabelTheme.typography.uiLabel,
                color = BabelTheme.colors.inkPrimary,
            )
            // Spec 13: the desk that owns this error type signs the recap.
            Text(
                text = role.characterNameJa,
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary,
            )
        }
        BabelBadge(
            text = "${breakdown.mistakeCount}",
            tone = BabelBadgeTone.Hint,
        )
    }
}

/** Maps a logged error category onto the newsroom desk that owns that beat. */
private fun deskForCategory(category: String): NewsroomRole = when (category) {
    "hiraganization", "stroke_order" -> NewsroomRole.GALLEY_PROOFREADER
    "attachment" -> NewsroomRole.COPY_EDITOR
    "register" -> NewsroomRole.BEAT_REPORTER
    else -> NewsroomRole.MANAGING_EDITOR
}

private fun categoryLabel(category: String): String = when (category) {
    "hiraganization" -> "読みの文脈"
    "stroke_order" -> "筆順"
    "attachment" -> "てにをはの接続"
    "register" -> "書きことば／話しことば"
    else -> category
}

private fun verdictStamp(tier: ReaderVerdictTier): String = when (tier) {
    ReaderVerdictTier.FRONT_PAGE_HIT -> "トップ面の出来"
    ReaderVerdictTier.SOLID_PRINT -> "まずまずの刷り"
    ReaderVerdictTier.NEEDS_SECOND_PASS -> "再校まわし"
}
