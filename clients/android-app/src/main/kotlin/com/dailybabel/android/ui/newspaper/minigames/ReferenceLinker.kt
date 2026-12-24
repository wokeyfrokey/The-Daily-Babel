@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.newspaper.LetterBlockTile
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.newspaper.ReferenceLinkerBlock
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 6 — Reference Linker (`anaphora` — Alphonse).
 *
 * Highlights the target pronoun/omitted-subject verb inline inside
 * `paragraphMarkup` (preferring the last match when `targetSpan` is absent),
 * provides a backward-looking `SlotDirectionalCue`, and supports passage audio.
 */
@Composable
fun ReferenceLinker(
    block: ReferenceLinkerBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onWrongAttempt: () -> Unit = {},
) {
    var selectedNoun by remember(block.blockId) { mutableStateOf<String?>(null) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current

    SkeletonMinigameCard(kind = block.kind, solved = block.solved, modifier = modifier) {
        SlotPrompt(text = "The subject is missing — who or what does the glowing word point to?")
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        SlotCanvas {
            HighlightedRubyText(
                markup = block.paragraphMarkup,
                targetSurface = block.verb,
                targetSpan = block.targetSpan,
                preferLastMatch = true,
                highlightKind = InlineHighlightKind.Accent,
                policy = RubyPolicy.All,
                baseStyle = BabelTheme.typography.articleBody,
            )

            Spacer(Modifier.height(BabelTheme.spacing.sm))
            // Figma 1:318 gutter lane: the pointing verb and its referent sit at
            // opposite ends of a link arc — dashed amber while pending, solid
            // green on a correct link, solid red pen on a rejected one.
            Row(verticalAlignment = Alignment.CenterVertically) {
                LetterBlockTile(
                    text = "→ ${block.verb}",
                    isHinted = true,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(BabelTheme.spacing.linkArcHeight),
                ) {
                    // Composable palette reads hoisted out of the draw lambda.
                    val linkState = when {
                        selectedNoun == null -> null
                        selectedNoun == block.correctNoun -> true
                        else -> false
                    }
                    val linkColor = when (linkState) {
                        true -> BabelTheme.colors.stampGreen
                        false -> BabelTheme.colors.redPenAccent
                        else -> BabelTheme.colors.hintAmber
                    }
                    val strokeBase = BabelTheme.spacing.hairlineRule
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = strokeBase.toPx().coerceAtLeast(2f)
                        val arc = Path().apply {
                            moveTo(0f, size.height)
                            quadraticBezierTo(size.width / 2f, 0f, size.width, size.height)
                        }
                        drawPath(
                            path = arc,
                            color = linkColor,
                            style = Stroke(
                                width = stroke,
                                pathEffect = if (linkState == null) {
                                    PathEffect.dashPathEffect(
                                        floatArrayOf(stroke * 3f, stroke * 3f),
                                    )
                                } else {
                                    null
                                },
                            ),
                        )
                        drawCircle(color = linkColor, radius = stroke, center = Offset(0f, size.height))
                        drawCircle(color = linkColor, radius = stroke, center = Offset(size.width, size.height))
                    }
                }
                Spacer(Modifier.width(BabelTheme.spacing.sm))
                LetterBlockTile(
                    text = selectedNoun ?: "？",
                    isPlaced = selectedNoun != null && selectedNoun == block.correctNoun,
                    isError = selectedNoun != null && selectedNoun != block.correctNoun,
                )
            }

            Spacer(Modifier.height(BabelTheme.spacing.sm))
            SlotDirectionalCue(
                cueText = "← Back up to the previous sentence — find who or what " +
                    "「${block.verb}」 points to.",
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        SlotActions {
            BabelButton(
                label = "Listen to the Passage",
                onClick = {
                    runCatching {
                        speechEngine?.speak(block.paragraphMarkup.rubyBaseText(), speechRate)
                    }
                },
                tone = BabelButtonTone.Listen,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(BabelTheme.spacing.md))

        SlotTray(label = "Earlier Nouns") {
            // Figma 1:318: candidate targets sit under a thin amber wash so the
            // linking row reads as "targets", not plain tray tiles.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BabelTheme.colors.brandOrange50, BabelTheme.shapes.card)
                    .padding(BabelTheme.spacing.xs),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
                ) {
                    block.nounOptions.forEach { noun ->
                        val isSelected = selectedNoun == noun
                        LetterBlockTile(
                            text = noun,
                            isPlaced = isSelected && noun == block.correctNoun,
                            isError = isSelected && noun != block.correctNoun,
                            enabled = !block.solved,
                            onClick = {
                                selectedNoun = noun
                                if (noun == block.correctNoun) onSolved(block.blockId) else onWrongAttempt()
                            },
                        )
                    }
                }
            }
        }

        if (selectedNoun != null) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            SlotFeedback(
                text = if (selectedNoun == block.correctNoun) {
                    "つながった。どうしがさしているもの、みつけたね。"
                } else {
                    "そのことばはこの文中にあるけど、「${block.verb}」より前の流れを見直してみよう。"
                },
                correct = selectedNoun == block.correctNoun,
            )
            // Figma 1:318: second action row — clear the link without leaving the desk.
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            SlotActions {
                BabelButton(
                    label = "Reset",
                    onClick = { selectedNoun = null },
                    tone = BabelButtonTone.Outline,
                    enabled = !block.solved,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
