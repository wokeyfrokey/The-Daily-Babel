package com.dailybabel.android.ui.components.primitives

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Newspaper column card: elevated paper, crisp corners, one hairline ink rule.
 *
 * Stateless and token-only. `contentPadding` defaults to the `md` rhythm, but is
 * exposed so dense archive rows can tighten it without re-implementing the card.
 */
@Composable
fun BabelCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = BabelTheme.shapes.card,
    contentPadding: PaddingValues = PaddingValues(BabelTheme.spacing.md),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = BabelTheme.colors
    val border = BorderStroke(BabelTheme.spacing.hairline, colors.inkHairline)

    if (onClick == null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = colors.paperElevated,
            contentColor = colors.inkPrimary,
            border = border
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = colors.paperElevated,
            contentColor = colors.inkPrimary,
            border = border
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}
