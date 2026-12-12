@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.primitives.BabelWordTile
import com.dailybabel.android.ui.components.primitives.WordTileSocket
import com.dailybabel.android.ui.newspaper.ReferenceLinkerBlock
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 6 — Reference Linker (N3–N1).
 *
 * Tap the omitted-subject verb, then link it to the antecedent noun earlier in
 * the paragraph. The sentence stays in ruby until the link is resolved.
 */
@Composable
fun ReferenceLinker(
    block: ReferenceLinkerBlock,
    onSolved: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedNoun by remember(block.blockId) { mutableStateOf<String?>(null) }

    MinigameShell(kind = block.kind, solved = block.solved, modifier = modifier) {
        Text(
            text = "The subject is omitted. Who or what does the verb refer to?",
            style = BabelTheme.typography.microDiagnostic,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.sm))

        FuriganaRubyText(
            markup = block.paragraphMarkup,
            policy = RubyPolicy.All,
            baseStyle = BabelTheme.typography.articleBody
        )

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        BabelWordTile(
            text = "→ ${block.verb}",
            socket = WordTileSocket.Hinted
        )

        Spacer(Modifier.height(BabelTheme.spacing.md))
        Text(
            text = "LINK TO ANTECEDENT",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.sm)) {
            block.nounOptions.forEach { noun ->
                BabelWordTile(
                    text = noun,
                    socket = when {
                        selectedNoun != noun -> WordTileSocket.None
                        noun == block.correctNoun -> WordTileSocket.Valid
                        else -> WordTileSocket.Rejected
                    },
                    enabled = !block.solved,
                    onClick = {
                        selectedNoun = noun
                        if (noun == block.correctNoun) onSolved(block.blockId)
                    }
                )
            }
        }

        if (selectedNoun != null) {
            Spacer(Modifier.height(BabelTheme.spacing.sm))
            MinigameFeedback(
                text = if (selectedNoun == block.correctNoun) {
                    "Linked. The umbrella is what got put on the lost-property shelf."
                } else {
                    "That noun is present, but the verb's object is the thing that was picked up."
                },
                correct = selectedNoun == block.correctNoun
            )
        }
    }
}
