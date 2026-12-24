@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.dailybabel.android.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.newspaper.PaperElevationLevel
import com.dailybabel.android.ui.components.newspaper.paperSheet
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelCard
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.domain.model.DatasetAttributionEntry

/**
 * Pull-open Open-Source Licenses & Attributions sheet (spec 06 §1, spec 07 M5).
 *
 * Renders every [DatasetAttributionEntry] from `LibraryUiState.attributions` — the
 * licenses.json / `data_sources_attribution` mirror — as a token-only credit card:
 * dataset name, an SPDX license [BabelBadge], the attribution notice, and a
 * tap-to-reveal source URL / retrieval date. Collectively this credits EDRDG
 * (JMdict & KANJIDIC2), KanjiVG (Ulrich Apel), the Tatoeba Project, and Google
 * Noto Fonts. Uses `BabelTheme` and `BabelMotion` tokens exclusively.
 */
@Composable
fun LicensesAttributionSheet(
    attributions: List<DatasetAttributionEntry>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    var expandedSourceId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
        containerColor = colors.paperElevated,
        contentColor = colors.inkPrimary,
        dragHandle = {
            Surface(
                modifier = Modifier
                    .padding(vertical = spacing.sm)
                    .size(
                        width = spacing.sheetHandleWidth,
                        height = spacing.sheetHandleHeight
                    ),
                shape = CircleShape,
                color = colors.inkHairline
            ) {}
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = spacing.lg,
                    end = spacing.lg,
                    bottom = spacing.xl
                ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            Text(
                text = "OPEN SOURCE",
                style = BabelTheme.typography.stampLabel,
                color = colors.redPenAccent
            )
            Text(
                text = "Licenses & Credits",
                style = BabelTheme.typography.headline,
                color = colors.inkPrimary
            )
            Text(
                text = "Every dataset below is open-licensed. Full terms, " +
                    "maintainers, and upstream links, credited in kind.",
                style = BabelTheme.typography.microDiagnostic,
                color = colors.inkSecondary
            )

            BabelDivider()

            attributions.forEach { entry ->
                AttributionBlock(
                    entry = entry,
                    expanded = expandedSourceId == entry.sourceId,
                    onToggle = {
                        expandedSourceId =
                            if (expandedSourceId == entry.sourceId) null else entry.sourceId
                    }
                )
            }

            BabelDivider()

            Text(
                text = "Data © Electronic Dictionary Research and Development " +
                    "Group (JMdict, KANJIDIC2), Ulrich Apel / KanjiVG, the " +
                    "Tatoeba Project, and Google Fonts (Noto). ShareAlike terms " +
                    "apply to redistributed dictionary, kanji, and stroke data.",
                style = BabelTheme.typography.microDiagnostic,
                color = colors.inkSecondary
            )

            BabelButton(
                label = "Close",
                onClick = onDismiss,
                tone = BabelButtonTone.Outline,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AttributionBlock(
    entry: DatasetAttributionEntry,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val motion = BabelTheme.motion

    BabelCard(
        onClick = onToggle,
        modifier = Modifier.paperSheet(PaperElevationLevel.Recessed),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.datasetName,
                modifier = Modifier.weight(1f),
                style = BabelTheme.typography.uiLabel,
                color = colors.inkPrimary
            )
            BabelBadge(
                text = entry.licenseSpdx,
                tone = BabelBadgeTone.Section
            )
        }

        Spacer(Modifier.height(spacing.xs))
        Text(
            text = entry.attributionText,
            style = BabelTheme.typography.microDiagnostic,
            color = colors.inkSecondary
        )

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(motion.standardTransition),
            exit = fadeOut(motion.standardTransition)
        ) {
            Column {
                Spacer(Modifier.height(spacing.xs))
                Text(
                    text = entry.sourceUrl,
                    style = BabelTheme.typography.microDiagnostic,
                    color = colors.inkPrimary
                )
                Spacer(Modifier.height(spacing.xs))
                Text(
                    text = "retrieved ${entry.retrievedDate}",
                    style = BabelTheme.typography.microDiagnostic,
                    color = colors.inkHairline
                )
            }
        }

        if (!expanded) {
            Spacer(Modifier.height(spacing.xs))
            Text(
                text = "Tap for source URL & retrieval date",
                style = BabelTheme.typography.microDiagnostic,
                color = colors.inkHairline
            )
        }
    }
}
