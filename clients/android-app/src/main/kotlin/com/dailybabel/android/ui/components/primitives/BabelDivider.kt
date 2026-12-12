package com.dailybabel.android.ui.components.primitives

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Single or double horizontal newspaper rule (spec 04 §2).
 *
 * A double rule uses [com.dailybabel.android.ui.theme.BabelSpacing.mastheadRule]
 * for the top line and a hairline for the second, mimicking broadsheet mastheads.
 */
@Composable
fun BabelDivider(
    modifier: Modifier = Modifier,
    doubleRule: Boolean = false,
    strong: Boolean = false
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val thickness = if (strong || doubleRule) spacing.mastheadRule else spacing.hairline
    val color = if (strong || doubleRule) colors.inkPrimary else colors.inkHairline

    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(thickness)
                .background(color)
        )
        if (doubleRule) {
            Spacer(Modifier.height(spacing.xs))
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(spacing.hairline)
                    .background(color)
            )
        }
    }
}
