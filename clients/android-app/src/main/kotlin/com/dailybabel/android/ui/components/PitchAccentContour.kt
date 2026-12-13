package com.dailybabel.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * One mora of a Tokyo-style pitch contour: its kana label and whether the
 * pitch plateaus high or falls low on it. Never carries romaji.
 */
@Immutable
data class PitchMora(
    val mora: String,
    val isHigh: Boolean,
)

/**
 * Kana code points that fuse into the preceding mora (small ya/yu/yoro rows and
 * foreign elongation marks). The small-tsu っ is deliberately **not** here: it
 * is a syllabic onset and counts as its own mora for pitch purposes.
 */
private val CombiningSmallKana = setOf(
    'ァ', 'ィ', 'ゥ', 'ェ', 'ォ',
    'ャ', 'ュ', 'ョ', 'ヮ',
    'ゕ', 'ゖ', // archaic small ka/ke (rare)
)

private fun Char.isKana(): Boolean =
    this in '\u3041'..'\u3096' || // hiragana (voiced marks are precomposed)
        this in '\u30A1'..'\u30FF' || // katakana (incl. small tsu っ and ー)
        this == 'ー' || // katakana prolonged sound mark
        this == 'ヽ' || this == 'ヾ' // iteration marks

/** Split kana text into mora units; kanji, spaces, and punctuation drop out. */
internal fun splitIntoMorae(text: String): List<String> {
    val morae = mutableListOf<String>()
    for (ch in text) {
        if (!ch.isKana()) continue
        if (ch in CombiningSmallKana && morae.isNotEmpty()) {
            morae[morae.lastIndex] = morae.last() + ch
        } else {
            morae += ch.toString()
        }
    }
    return morae
}

/**
 * Derive the Tokyo (Keiyo-system) high/low pattern for a standalone noun.
 *
 * [step] is the accented mora count: `0` = 平板 (heiban, no drop), `k` means
 * morae `1..k` stay high and the pitch falls after mora `k`. Returns `null`
 * only when the reading carries no kana to place.
 */
internal fun deriveTokyoPitchContour(
    reading: String,
    step: Int,
    total: Int,
): List<PitchMora>? {
    if (total <= 0) return null // no accent data recorded: invent no pattern
    val morae = splitIntoMorae(reading)
    if (morae.isEmpty()) return null
    val drop = step.coerceIn(0, morae.size)
    return morae.mapIndexed { index, mora ->
        PitchMora(mora = mora, isHigh = drop <= 0 || index < drop)
    }
}

/**
 * Tokyo pitch-accent mora contour for the Word Anatomy sheet (Milestone 7).
 *
 * Draws one plateau per mora at the high/low rail, joins consecutive morae,
 * and paints the fall after the accent nucleus in `redPenAccent` so the drop
 * point reads like the editor's pen. Kana sit under their own plateau; the
 * whole component is token-only (spacing shapes the rails and dots).
 */
@Composable
fun PitchAccentContour(
    morae: List<PitchMora>,
    modifier: Modifier = Modifier,
    trailingDrop: Boolean = false,
) {
    if (morae.isEmpty()) return
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val density = LocalDensity.current
    val dotRadius = with(density) { (spacing.socketIndicator / 2f).toPx() }
    val railStroke = with(density) { spacing.activeSocket.toPx() }
    val lineGap = with(density) { spacing.xs.toPx() }

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(spacing.lg)
        ) {
            val cell = size.width / morae.size
            val highY = dotRadius + lineGap / 2f
            val lowY = size.height - dotRadius - lineGap / 2f
            var previousRight: Offset? = null

            morae.forEachIndexed { index, mora ->
                val y = if (mora.isHigh) highY else lowY
                val segStart = Offset(index * cell + cell * 0.16f, y)
                val segEnd = Offset((index + 1) * cell - cell * 0.16f, y)
                previousRight?.let { previous ->
                    if (previous.y != y) {
                        // The fall (or rise) between plateaus gets the red pen.
                        drawLine(
                            color = colors.redPenAccent,
                            start = Offset((previous.x + segStart.x) / 2f, previous.y),
                            end = Offset((previous.x + segStart.x) / 2f, y),
                            strokeWidth = railStroke,
                        )
                    } else {
                        drawLine(
                            color = colors.inkPrimary,
                            start = previous,
                            end = segStart,
                            strokeWidth = railStroke,
                        )
                    }
                }
                drawLine(
                    color = colors.inkPrimary,
                    start = segStart,
                    end = segEnd,
                    strokeWidth = railStroke,
                )
                drawCircle(
                    color = if (mora.isHigh) colors.inkPrimary else colors.strokeGhost,
                    radius = dotRadius,
                    center = Offset(segEnd.x, y),
                )
                previousRight = segEnd
            }

            // The nucleus can sit on the final mora; its fall lands on the next
            // particle, so mark it as an outgoing drop at the right edge.
            if (trailingDrop && morae.last().isHigh) {
                drawLine(
                    color = colors.redPenAccent,
                    start = Offset(size.width - cell * 0.16f, highY),
                    end = Offset(size.width - cell * 0.16f, lowY),
                    strokeWidth = railStroke,
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            morae.forEach { mora ->
                Text(
                    text = mora.mora,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = spacing.xs),
                    style = BabelTheme.typography.uiLabel,
                    color = if (mora.isHigh) colors.inkPrimary else colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "東京式 · 音の高低",
                style = BabelTheme.typography.stampLabel,
                color = colors.inkSecondary,
            )
        }
    }
}
