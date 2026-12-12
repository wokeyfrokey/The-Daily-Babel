package com.dailybabel.android.ui.components.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Stateless placeholder body used by every Milestone 0 loop tab.
 *
 * It is deliberately domain-agnostic (no Japanese grammar, no SM-2 knowledge)
 * and consumes only design tokens — no raw colors, `dp`, or `sp` here.
 */
@Composable
fun BabelLoopPlaceholder(
    eyebrow: String,
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BabelTheme.colors.paperBase)
            .padding(
                horizontal = BabelTheme.spacing.lg,
                vertical = BabelTheme.spacing.xl
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = eyebrow,
            style = BabelTheme.typography.uiLabel,
            color = BabelTheme.colors.redPenAccent,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(BabelTheme.spacing.sm))

        Text(
            text = title,
            style = BabelTheme.typography.masthead,
            color = BabelTheme.colors.inkPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(BabelTheme.spacing.md))

        HorizontalDivider(
            thickness = BabelTheme.spacing.hairline,
            color = BabelTheme.colors.inkHairline
        )

        Spacer(Modifier.height(BabelTheme.spacing.md))

        Text(
            text = body,
            style = BabelTheme.typography.articleBody,
            color = BabelTheme.colors.inkSecondary,
            textAlign = TextAlign.Center
        )
    }
}
