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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.dailybabel.android.ui.components.RubyHeadline
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.theme.BabelTheme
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
    val stampScale by animateFloatAsState(
        targetValue = if (grading.isDistributed) 1f else 0.6f,
        animationSpec = BabelTheme.motion.stampSlam,
        label = "pressStamp",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BabelTheme.colors.paperBase)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = BabelTheme.spacing.md),
    ) {
        Spacer(Modifier.height(BabelTheme.spacing.md))
        NewspaperTopBar(
            eyebrow = "DISTRIBUTION & GRADING",
            title = "The Press Room",
            onBack = onBackToDesk,
            backLabel = "← Desk",
        )

        BabelCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EDITION No. ${grading.edition.editionNumber}",
                        style = BabelTheme.typography.stampLabel,
                        color = BabelTheme.colors.inkSecondary,
                    )
                    RubyHeadline(markup = grading.edition.titleTarget)
                }
                if (grading.isDistributed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer {
                            scaleX = stampScale
                            scaleY = stampScale
                        },
                    ) {
                        BabelBadge(text = "PUBLISHED", tone = BabelBadgeTone.Published)
                    }
                }
            }
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            if (grading.isDistributed) {
                Text(
                    text = "The edition is on the rack and in the archive.",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.stampGreen,
                )
            } else {
                Text(
                    text = "Every desk is stamped. Slam the press to print today's run.",
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkSecondary,
                )
                Spacer(Modifier.height(BabelTheme.spacing.sm))
                BabelButton(
                    label = "Send to Press",
                    onClick = onGoToPress,
                    tone = BabelButtonTone.Ink,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelDivider(doubleRule = true)
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        BabelCard {
            Text(
                text = "READER GRADING",
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary,
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = summary.readerVerdictTier.headline,
                style = BabelTheme.typography.headline,
                color = BabelTheme.colors.inkPrimary,
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            Text(
                text = summary.readerVerdictTier.editorNote,
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary,
            )
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
            ) {
                StatCell(
                    label = "FIRST TRY",
                    value = "${summary.firstTryCleanCount}/${summary.totalBlocks}",
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    label = "HINTS",
                    value = summary.hintAssistedCount.toString(),
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    label = "ACCURACY",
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

        if (summary.mistakeBreakdowns.isNotEmpty()) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            BabelCard {
                Text(
                    text = "MISTAKE RECAP",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.inkSecondary,
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                summary.mistakeBreakdowns.forEach { breakdown ->
                    BreakdownRow(breakdown = breakdown)
                }
                if (summary.suggestsRipReview) {
                    Spacer(Modifier.height(BabelTheme.spacing.sm))
                    val target = summary.mistakeBreakdowns
                        .firstOrNull { it.category == "hiraganization" || it.category == "stroke_order" }
                        ?.sampleItemRefIds
                        ?.firstOrNull()
                    BabelButton(
                        label = "Review these kanji in THE RIP",
                        onClick = { if (target != null) onInspectWord(target) },
                        tone = BabelButtonTone.Outline,
                        enabled = target != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
        ) {
            BabelButton(
                label = "Back to desk",
                onClick = onBackToDesk,
                tone = BabelButtonTone.Outline,
                modifier = Modifier.weight(1f),
            )
            BabelButton(
                label = "Next edition",
                onClick = onNextEdition,
                tone = BabelButtonTone.Ink,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(BabelTheme.spacing.lg))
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
private fun BreakdownRow(breakdown: ErrorCategoryBreakdown) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = BabelTheme.spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = categoryLabel(breakdown.category),
            style = BabelTheme.typography.uiLabel,
            color = BabelTheme.colors.inkPrimary,
        )
        BabelBadge(
            text = "${breakdown.mistakeCount}",
            tone = BabelBadgeTone.Hint,
        )
    }
}

private fun categoryLabel(category: String): String = when (category) {
    "hiraganization" -> "Contextual readings"
    "stroke_order" -> "Stroke order"
    "attachment" -> "Grammar attachments"
    "register" -> "Written vs. spoken register"
    else -> category
}

private fun verdictStamp(tier: ReaderVerdictTier): String = when (tier) {
    ReaderVerdictTier.FRONT_PAGE_HIT -> "FRONT PAGE HIT"
    ReaderVerdictTier.SOLID_PRINT -> "SOLID PRINT RUN"
    ReaderVerdictTier.NEEDS_SECOND_PASS -> "SECOND PASS QUEUED"
}
