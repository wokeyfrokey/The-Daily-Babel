package com.dailybabel.android.ui.newspaper.minigames

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.components.FuriganaRubyText
import com.dailybabel.android.ui.components.RubyPolicy
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.newspaper.LocalEnglishVisible
import com.dailybabel.android.ui.newspaper.RedPenBlock
import com.dailybabel.android.ui.newspaper.RedPenOption
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Minigame 4 — Fact-Checker's Red Pen.
 *
 * The draft column is printed with one flagged span; tapping a correction
 * reveals a 1–2 line attachment diagnostic. Wrong picks stay retryable.
 */
@Composable
fun RedPenFactCheck(
    block: RedPenBlock,
    onSolved: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var picked by remember(block.blockId) { mutableStateOf<RedPenOption?>(null) }

    MinigameShell(kind = block.kind, solved = block.solved, modifier = modifier) {
        Text(
            text = "DRAFT COLUMN",
            style = BabelTheme.typography.stampLabel,
            color = BabelTheme.colors.inkSecondary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        FuriganaRubyText(
            markup = block.draftMarkup,
            policy = RubyPolicy.All,
            baseStyle = BabelTheme.typography.articleBody
        )

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        Surface(
            shape = BabelTheme.shapes.card,
            color = BabelTheme.colors.paperSubtle,
            border = BorderStroke(BabelTheme.spacing.hairline, BabelTheme.colors.redPenAccent)
        ) {
            Column(modifier = Modifier.padding(BabelTheme.spacing.sm)) {
                Text(
                    text = "FLAGGED · ATTACHMENT",
                    style = BabelTheme.typography.stampLabel,
                    color = BabelTheme.colors.redPenAccent
                )
                FuriganaRubyText(
                    markup = block.errorMarkup,
                    policy = RubyPolicy.All,
                    baseStyle = BabelTheme.typography.headline
                )
            }
        }

        Spacer(Modifier.height(BabelTheme.spacing.sm))
        Text(
            text = "Choose the correction that repairs the attachment.",
            style = BabelTheme.typography.uiLabel,
            color = BabelTheme.colors.inkPrimary
        )
        Spacer(Modifier.height(BabelTheme.spacing.xs))

        if (block.options.isEmpty()) {
            Text(
                text = "No corrections are loaded for this draft yet.",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkSecondary
            )
            return@MinigameShell
        }

        block.options.forEach { option ->
            BabelButton(
                label = option.text,
                onClick = {
                    picked = option
                    if (option.isCorrect) onSolved(block.blockId)
                },
                tone = if (picked == option && option.isCorrect) {
                    BabelButtonTone.Stamp
                } else {
                    BabelButtonTone.Outline
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = BabelTheme.spacing.xs)
            )
            if (picked == option) {
                Spacer(Modifier.height(BabelTheme.spacing.xs))
                if (LocalEnglishVisible.current) {
                    MinigameFeedback(
                        text = option.diagnostic,
                        correct = option.isCorrect
                    )
                }
                if (option.isCorrect && block.diagnosticJa.isNotBlank()) {
                    Text(
                        text = block.diagnosticJa,
                        style = BabelTheme.typography.microDiagnostic,
                        color = BabelTheme.colors.stampGreen
                    )
                }
            }
        }
    }
}
