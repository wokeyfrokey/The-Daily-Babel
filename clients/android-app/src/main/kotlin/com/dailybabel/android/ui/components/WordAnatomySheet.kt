@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)

package com.dailybabel.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.theme.BabelTheme

/** Etymological layer of a Japanese word (spec 03 §2.2). */
enum class LexicalStratum(val label: String) {
    Wago("wago · native Japanese"),
    Kango("kango · Sino-Japanese"),
    Gairaigo("gairaigo · loanword")
}

/** Diegetic Japanese stratum badge (the English [label] stays a drawer-only gloss). */
internal fun stratumLabelJa(stratum: LexicalStratum): String = when (stratum) {
    LexicalStratum.Wago -> "和語"
    LexicalStratum.Kango -> "漢語"
    LexicalStratum.Gairaigo -> "外来語"
}

/** One radical component of a kanji, e.g. `氵` = water. */
@Immutable
data class RadicalPart(
    val glyph: String,
    val meaning: String
)

/**
 * UI-only projection of `lexical_items` + `script_characters`.
 *
 * The ViewModel maps database rows into this shape; the sheet itself never sees
 * SQLDelight or JSON.
 */
@Immutable
data class WordAnatomy(
    val headword: String,
    val reading: String,
    val posTag: String,
    val stemSocket: String,
    val stratum: LexicalStratum,
    val gloss: String,
    val radicals: List<RadicalPart>,
    val pitchAccentStep: Int,
    val pitchAccentTotal: Int,
    val funFactNote: String? = null,
    /**
     * Explicit Tokyo mora pattern (Milestone 7). When provided the sheet draws
     * the full contour instead of the compact step dots.
     */
    val pitchAccentMora: List<PitchMora>? = null,
) {
    /** Mora data wins; otherwise the kana reading + step still place a contour. */
    val moraContour: List<PitchMora>?
        get() = pitchAccentMora?.takeIf { it.isNotEmpty() }
            ?: deriveTokyoPitchContour(reading, pitchAccentStep, pitchAccentTotal)
}

/**
 * Pull-open word anatomy bottom sheet (spec 03 §2.2).
 *
 * Front summary: POS tag, stem socket, audio replay.
 * Anatomy drawer: lexical stratum, radical breakdown, pitch-accent step, and
 * the curated `fun_fact_note`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordAnatomySheet(
    anatomy: WordAnatomy,
    onDismissRequest: () -> Unit,
    onReplayAudio: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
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
                .padding(
                    start = spacing.lg,
                    end = spacing.lg,
                    bottom = spacing.xl
                )
        ) {
            Text(
                text = anatomy.headword,
                style = BabelTheme.typography.kanjiDisplay,
                color = colors.inkPrimary
            )
            Text(
                text = anatomy.reading,
                style = BabelTheme.typography.furiganaRuby,
                color = colors.inkSecondary
            )
            Spacer(Modifier.height(spacing.xs))
            Text(
                text = anatomy.gloss,
                style = BabelTheme.typography.articleBody,
                color = colors.inkPrimary
            )
            Spacer(Modifier.height(spacing.md))

            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BabelBadge(text = anatomy.posTag, tone = BabelBadgeTone.Tier)
                BabelBadge(text = anatomy.stemSocket, tone = BabelBadgeTone.Section)
            }

            Spacer(Modifier.height(spacing.md))
            BabelDivider()
            Spacer(Modifier.height(spacing.md))

            AnatomyRow(label = "ことばの成り立ち") {
                BabelBadge(text = stratumLabelJa(anatomy.stratum), tone = BabelBadgeTone.Section)
            }

            Spacer(Modifier.height(spacing.md))

            AnatomyRow(label = "部首のつぶ") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    anatomy.radicals.forEach { radical ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = BabelTheme.shapes.tile,
                                color = colors.paperSubtle,
                                border = BorderStroke(spacing.hairline, colors.inkHairline)
                            ) {
                                Text(
                                    text = radical.glyph,
                                    modifier = Modifier.padding(
                                        horizontal = spacing.sm,
                                        vertical = spacing.xs
                                    ),
                                    style = BabelTheme.typography.uiLabel,
                                    color = colors.inkPrimary
                                )
                            }
                            Spacer(Modifier.size(spacing.xs))
                            Text(
                                text = radical.meaning,
                                style = BabelTheme.typography.microDiagnostic,
                                color = colors.inkSecondary
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(spacing.md))

            AnatomyRow(label = "アクセント") {
                val contour = anatomy.moraContour
                Text(
                    text = if (anatomy.pitchAccentTotal > 0) {
                        "${anatomy.pitchAccentStep.coerceIn(0, anatomy.pitchAccentTotal)} / " +
                            "${anatomy.pitchAccentTotal} だん"
                    } else {
                        "音数のデータなし"
                    },
                    style = BabelTheme.typography.microDiagnostic,
                    color = colors.inkSecondary
                )
                if (contour != null) {
                    // Tokyo contour when mora data exists (explicit or derived
                    // from the kana reading); zero romaji by construction.
                    Spacer(Modifier.height(spacing.xs))
                    PitchAccentContour(
                        morae = contour,
                        trailingDrop = anatomy.pitchAccentMora == null &&
                            anatomy.pitchAccentTotal > 0 &&
                            anatomy.pitchAccentStep >= anatomy.pitchAccentTotal,
                    )
                } else {
                    Row(
                        modifier = Modifier.padding(top = spacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(anatomy.pitchAccentTotal.coerceAtLeast(0)) { index ->
                            Surface(
                                modifier = Modifier.size(spacing.sm),
                                shape = CircleShape,
                                color = if (index < anatomy.pitchAccentStep) {
                                    colors.hintAmber
                                } else {
                                    colors.paperSubtle
                                },
                                border = BorderStroke(spacing.hairline, colors.inkHairline)
                            ) {}
                        }
                    }
                }
            }

            anatomy.funFactNote?.let { note ->
                Spacer(Modifier.height(spacing.md))
                Surface(
                    shape = BabelTheme.shapes.card,
                    color = colors.paperSubtle
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.md)
                    ) {
                        Text(
                            text = "裏話",
                            style = BabelTheme.typography.stampLabel,
                            color = colors.hintAmber
                        )
                        Spacer(Modifier.height(spacing.xs))
                        Text(
                            text = note,
                            style = BabelTheme.typography.microDiagnostic,
                            color = colors.inkSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(spacing.lg))

            BabelButton(
                label = "Replay Audio",
                onClick = onReplayAudio,
                tone = BabelButtonTone.Listen,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(spacing.iconSmall),
                        tint = colors.brandTeal700
                    )
                }
            )
        }
    }
}

@Composable
private fun AnatomyRow(
    label: String,
    content: @Composable () -> Unit
) {
    Column {
        Text(
            text = label.uppercase(),
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary,
            textAlign = TextAlign.Start
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))
        content()
    }
}
