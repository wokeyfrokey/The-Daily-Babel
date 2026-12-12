package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.RubyHeadline
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.components.primitives.BabelDivider
import com.dailybabel.android.ui.newspaper.LocalEnglishVisible
import com.dailybabel.android.ui.newspaper.MorningClippingBlock
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 1 — Morning Clipping Strip (0 % warm-up).
 *
 * Surfaces three SM-2 due cards from past editions. The ViewModel owns the
 * schedule; this plugin only reports that all three were revisited.
 */
@Composable
fun MorningClippingStrip(
    block: MorningClippingBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var reviewed by remember(block.blockId) { mutableStateOf<Set<String>>(emptySet()) }

    MinigameShell(
        kind = block.kind,
        solved = block.solved,
        modifier = modifier
    ) {
        if (block.cards.isEmpty()) {
            Text(
                text = "No archived cards are due today. The strip refills tomorrow morning.",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
            return@MinigameShell
        }

        Text(
            text = "${block.cards.size} cards return from the archive today.",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        block.cards.forEach { card ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    RubyHeadline(markup = card.targetMarkup)
                    if (LocalEnglishVisible.current) {
                        Text(
                            text = card.gloss,
                            style = BabelTheme.typography.microDiagnostic,
                            color = BabelTheme.colors.inkSecondary
                        )
                    }
                }
                Spacer(Modifier.width(BabelTheme.spacing.sm))
                BabelBadge(text = "S${card.stage}", tone = BabelBadgeTone.Section)
                Spacer(Modifier.width(BabelTheme.spacing.sm))
                BabelButton(
                    label = if (card.id in reviewed) "Done" else "Review",
                    onClick = {
                        val next = reviewed + card.id
                        reviewed = next
                        if (next.size == block.cards.size) onSolved(block.blockId)
                    },
                    tone = if (card.id in reviewed) {
                        BabelButtonTone.Outline
                    } else {
                        BabelButtonTone.Ink
                    },
                    enabled = card.id !in reviewed && !block.solved
                )
            }
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            BabelDivider()
            Spacer(Modifier.height(BabelTheme.spacing.sm))
        }

        Text(
            text = "${reviewed.size} / ${block.cards.size} revisited",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )

        if (reviewed.size == block.cards.size || block.solved) {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            MinigameFeedback(
                text = "Strip cleared. Your recall is warmed up for the lead story.",
                correct = true
            )
        }
    }
}
