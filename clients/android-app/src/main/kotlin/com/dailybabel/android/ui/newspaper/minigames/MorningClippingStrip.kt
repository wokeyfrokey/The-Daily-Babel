package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.LocalEnglishVisible
import com.dailybabel.android.ui.components.LocalSpeechEngine
import com.dailybabel.android.ui.components.LocalSpeechRate
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.newspaper.MorningClippingBlock
import com.dailybabel.android.ui.theme.BabelTheme
import com.dailybabel.shared.data.model.TextSpan

/**
 * Minigame 1 — Morning Clipping Strip (`morning_clipping` — Luis).
 *
 * Surfaces due clippings from past editions with the target content word
 * highlighted inline, and unblocks edition completion when the queue is empty.
 */
@Composable
fun MorningClippingStrip(
    block: MorningClippingBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var reviewed by remember(block.blockId) { mutableStateOf<Set<String>>(emptySet()) }
    val speechEngine = LocalSpeechEngine.current
    val speechRate = LocalSpeechRate.current

    SkeletonMinigameCard(
        kind = block.kind,
        solved = block.solved,
        modifier = modifier,
    ) {
        if (block.cards.isEmpty()) {
            SlotPrompt(
                text = "きょう、アーカイブからひきだすきりぬきはありません。このきりぬきはあしたのあさ、あたらしいかみきれでうまります。",
            )
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            SlotActions {
                BabelButton(
                    label = "Continue",
                    onClick = { onSolved(block.blockId) },
                    tone = BabelButtonTone.Ink,
                    enabled = !block.solved,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            return@SkeletonMinigameCard
        }

        SlotPrompt(
            text = "${block.cards.size} clippings returned from the archive. " +
                "Tap Reread to hear the glowing word.",
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        SlotCanvas {
            block.cards.forEach { card ->
                val displayMarkup = card.contextSentence.ifBlank { card.targetMarkup }
                val targetSurface = card.targetSurface.ifBlank { card.targetMarkup }
                val targetSpan = if (card.contextSentence.isNotBlank() && card.targetEnd > card.targetStart) {
                    TextSpan(
                        start = card.targetStart,
                        end = card.targetEnd,
                        surface = targetSurface,
                    )
                } else {
                    null
                }

                Row(
                    // Figma 1:245: each clipping is a dashed scissor-cut slip.
                    modifier = Modifier
                        .fillMaxWidth()
                        .socketEdgeKit()
                        .padding(BabelTheme.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        HighlightedRubyText(
                            markup = displayMarkup,
                            targetSurface = targetSurface,
                            targetSpan = targetSpan,
                            highlightKind = InlineHighlightKind.Accent,
                            policy = RubyPolicy.All,
                            baseStyle = BabelTheme.typography.headline,
                        )
                        if (LocalEnglishVisible.current && card.gloss.isNotBlank()) {
                            Spacer(Modifier.height(BabelTheme.spacing.xs))
                            Text(
                                text = card.gloss,
                                style = BabelTheme.typography.microDiagnostic,
                                color = BabelTheme.colors.inkSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.width(BabelTheme.spacing.sm))
                    BabelBadge(text = "✂ S${card.stage}", tone = BabelBadgeTone.Section)
                    Spacer(Modifier.width(BabelTheme.spacing.sm))
                    BabelButton(
                        label = if (card.id in reviewed) "Done" else "Reread",
                        onClick = {
                            val spoken = card.targetMarkup.rubyBaseText()
                            runCatching { speechEngine?.speak(spoken, speechRate) }
                            val next = reviewed + card.id
                            reviewed = next
                            if (next.size == block.cards.size) onSolved(block.blockId)
                        },
                        tone = if (card.id in reviewed) {
                            BabelButtonTone.Outline
                        } else {
                            BabelButtonTone.Listen
                        },
                        enabled = card.id !in reviewed && !block.solved,
                    )
                }
                Spacer(Modifier.height(BabelTheme.spacing.sm))
                BabelDivider()
                Spacer(Modifier.height(BabelTheme.spacing.sm))
            }
        }

        Text(
            text = "Reread ${reviewed.size} / ${block.cards.size}",
            style = BabelTheme.typography.boardMeta,
            color = BabelTheme.colors.inkSecondary,
        )

        // Figma 1:245: column bin — dashed-socket tray collecting the cut clippings.
        Spacer(Modifier.height(BabelTheme.spacing.sm))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .socketEdgeKit(),
        ) {
            Column(modifier = Modifier.padding(BabelTheme.spacing.sm)) {
                Text(
                    text = "COLUMN BIN · ✂",
                    style = BabelTheme.typography.boardMeta,
                    color = BabelTheme.colors.inkSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                Text(
                    text = if (reviewed.isEmpty()) {
                        "—"
                    } else {
                        "✂ ${reviewed.size} / ${block.cards.size}"
                    },
                    style = BabelTheme.typography.microDiagnostic,
                    color = BabelTheme.colors.inkMuted,
                )
            }
        }

        if (reviewed.size == block.cards.size || block.solved) {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            SlotFeedback(
                text = "きりぬき、すっきり。トップニュースのよみごこちもよくなるはず。",
                correct = true,
            )
        }
    }
}
