package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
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
        // Only the register instruction is shown, never the target strings.
        SlotPrompt(text = "引用とコラム — 書きことばはコラムへ、話しことばはインタビューへ。")
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        SlotCanvas(shakeKey = shakeKey) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
            ) {
                RegisterBox(
                    title = "コラム",
                    tiles = articleTiles,
                    mismatchedTileIds = mismatchedTileIds,
                    modifier = Modifier.weight(1f),
                )
                RegisterBox(
                    title = "インタビュー",
                    tiles = interviewTiles,
                    mismatchedTileIds = mismatchedTileIds,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))

        SlotTray(label = "仕分けする文") {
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
                        label = "聴く",
                        onClick = {
                            runCatching {
                                speechEngine?.speak(tile.text.rubyBaseText(), speechRate)
                            }
                        },
                        tone = BabelButtonTone.Outline,
                    )
                    Spacer(Modifier.height(BabelTheme.spacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                    ) {
                        BabelButton(
                            label = "コラムへ",
                            onClick = {
                                assignment = assignment + (tile.id to false)
                                checkResult = null
                                mismatchedTileIds = emptySet()
                            },
                            tone = if (assignment[tile.id] == false) {
                                BabelButtonTone.Ink
                            } else {
                                BabelButtonTone.Outline
                            },
                            modifier = Modifier.weight(1f),
                        )
                        BabelButton(
                            label = "インタビューへ",
                            onClick = {
                                assignment = assignment + (tile.id to true)
                                checkResult = null
                                mismatchedTileIds = emptySet()
                            },
                            tone = if (assignment[tile.id] == true) {
                                BabelButtonTone.Ink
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
                label = "わりつけをかくにん",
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
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RegisterBox(
    title: String,
    tiles: List<QuoteTile>,
    mismatchedTileIds: Set<String>,
    modifier: Modifier = Modifier,
) {
    val hasMismatch = tiles.any { it.id in mismatchedTileIds }
    Surface(
        modifier = modifier,
        shape = BabelTheme.shapes.card,
        color = BabelTheme.colors.paperSubtle,
        border = BorderStroke(
            BabelTheme.spacing.hairline,
            if (hasMismatch) BabelTheme.colors.redPenAccent else BabelTheme.colors.inkHairline,
        ),
    ) {
        Column(modifier = Modifier.padding(BabelTheme.spacing.sm)) {
            Text(
                text = title,
                style = BabelTheme.typography.stampLabel,
                color = BabelTheme.colors.inkSecondary,
            )
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            if (tiles.isEmpty()) {
                Text(
                    text = "—",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkHairline,
                )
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
    }
}
