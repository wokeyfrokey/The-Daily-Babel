package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.newspaper.QuoteTile
import com.dailybabel.android.ui.newspaper.QuoteVsColumnBlock
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 5 — Quote vs. Column (`quote_vs_column` — Joshua).
 *
 * Keeps source quotes hidden, stacks long N3–N1 strip text above sort/listen
 * buttons, uses `FuriganaRubyText` + `SpeechEngine` for spoken-vs-written
 * cadence, and highlights which placed strip(s) failed on wrong check.
 */
@Composable
fun QuoteVsColumn(
    block: QuoteVsColumnBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {},
) {
    var assignment by remember(block.blockId) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var checkResult by remember(block.blockId) { mutableStateOf<Boolean?>(null) }
    var mismatchedTileIds by remember(block.blockId) { mutableStateOf<Set<String>>(emptySet()) }
    var shakeKey by remember(block.blockId) { mutableIntStateOf(0) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current

    val articleTiles = block.tiles.filter { assignment[it.id] == false }
    val interviewTiles = block.tiles.filter { assignment[it.id] == true }

    SkeletonMinigameCard(kind = block.kind, solved = block.solved, modifier = modifier) {
        if (block.tiles.isEmpty()) {
            SlotPrompt(text = "この号にはまだストリップがとどいていません。")
            return@SkeletonMinigameCard
        }

        // The two source quotes are the answer key: they stay out of the canvas.
        // The instruction is operational chrome (English-first, Figma 26:18);
        // the JP masthead "引用とコラム" lives in the SlotHeader badge.
        SlotPrompt(text = "Sort each strip into Column (written) or Interview (spoken)")
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        SlotCanvas(shakeKey = shakeKey) {
            DropZonePair(
                leftLabel = "COLUMN · WRITTEN",
                rightLabel = "INTERVIEW · SPOKEN",
                leftMismatched = articleTiles.any { it.id in mismatchedTileIds },
                rightMismatched = interviewTiles.any { it.id in mismatchedTileIds },
                leftContent = { PlacedStrips(articleTiles, mismatchedTileIds) },
                rightContent = { PlacedStrips(interviewTiles, mismatchedTileIds) },
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))

        SlotTray(label = "Strips to sort") {
            block.tiles.forEach { tile ->
                val isMismatch = tile.id in mismatchedTileIds
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = BabelTheme.spacing.xs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FuriganaRubyText(
                            markup = tile.text,
                            policy = RubyPolicy.All,
                            baseStyle = BabelTheme.typography.uiLabel,
                            color = if (isMismatch) {
                                BabelTheme.colors.redPenAccent
                            } else {
                                BabelTheme.colors.inkPrimary
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (isMismatch) {
                            BabelBadge(text = "要確認", tone = BabelBadgeTone.Error)
                        }
                    }
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    BabelButton(
                        label = "Listen",
                        onClick = {
                            runCatching {
                                speechEngine?.speak(tile.text.rubyBaseText(), speechRate)
                            }
                        },
                        tone = BabelButtonTone.Listen,
                    )
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    ) {
                        BabelButton(
                            label = "→ Column",
                            onClick = {
                                assignment = assignment + (tile.id to false)
                                checkResult = null
                                mismatchedTileIds = emptySet()
                            },
                            tone = if (assignment[tile.id] == false) {
                                BabelButtonTone.Cta
                            } else {
                                BabelButtonTone.Outline
                            },
                            modifier = Modifier.weight(1f),
                        )
                        BabelButton(
                            label = "→ Interview",
                            onClick = {
                                assignment = assignment + (tile.id to true)
                                checkResult = null
                                mismatchedTileIds = emptySet()
                            },
                            tone = if (assignment[tile.id] == true) {
                                BabelButtonTone.Cta
                            } else {
                                BabelButtonTone.Outline
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    BabelDivider()
                }
            }
        }

        checkResult?.let { correct ->
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            SlotFeedback(
                text = if (correct) {
                    "かんせい。書きことばはコラムに、話しことばはインタビューに。"
                } else {
                    "わりつけがちがう。文末の「だ・である」（コラム）と「です・ます／〜ね」（インタビュー）を見分けよう。"
                },
                correct = correct,
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        SlotActions {
            BabelButton(
                label = "Check Placement",
                tone = BabelButtonTone.Cta,
                onClick = {
                    val allPlaced = block.tiles.isNotEmpty() &&
                        block.tiles.all { it.id in assignment }
                    val wrongIds = if (allPlaced) {
                        block.tiles
                            .filter { assignment[it.id] != it.belongsToInterview }
                            .map { it.id }
                            .toSet()
                    } else {
                        emptySet()
                    }
                    val allCorrect = allPlaced && wrongIds.isEmpty()
                    checkResult = allCorrect
                    mismatchedTileIds = wrongIds
                    if (allCorrect) {
                        onSolved(block.blockId)
                    } else if (allPlaced) {
                        shakeKey += 1
                        onWrongAttempt()
                    }
                },
                enabled = assignment.size >= block.tiles.size && !block.solved,
                modifier = Modifier.weight(2f),
            )
            BabelButton(
                label = "Reset",
                onClick = {
                    assignment = emptyMap()
                    checkResult = null
                    mismatchedTileIds = emptySet()
                },
                tone = BabelButtonTone.Outline,
                enabled = assignment.isNotEmpty() && !block.solved,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Placed strips inside one [DropZonePair] zone: JP content, red-pen failures. */
@Composable
private fun ColumnScope.PlacedStrips(
    tiles: List<QuoteTile>,
    mismatchedTileIds: Set<String>,
) {
    if (tiles.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .socketEdgeKit(),
        ) {
            Text(
                text = "—",
                style = BabelTheme.typography.uiLabel,
                color = BabelTheme.colors.inkHairline,
                modifier = Modifier.padding(BabelTheme.spacing.sm),
            )
        }
    } else {
        tiles.forEach { tile ->
            val failed = tile.id in mismatchedTileIds
            FuriganaRubyText(
                markup = tile.text,
                policy = RubyPolicy.All,
                baseStyle = BabelTheme.typography.uiLabel,
                color = if (failed) {
                    BabelTheme.colors.redPenAccent
                } else {
                    BabelTheme.colors.inkPrimary
                },
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
        }
    }
}
