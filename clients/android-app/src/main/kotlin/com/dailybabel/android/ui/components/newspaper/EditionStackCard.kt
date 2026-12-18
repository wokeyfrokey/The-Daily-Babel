package com.dailybabel.android.ui.components.newspaper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Physical stacked-broadsheet card wrapper for `NewspaperScreen` editions.
 *
 * Draws layered page-edge shadow tokens and subtle [stackRotationDegrees]
 * behind the sheet while keeping the outer [onClick] hitbox completely flat,
 * rectangular, and generous at 360dp width.
 */
@Composable
fun EditionStackCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stackRotationDegrees: Float = 0f,
    contentPadding: PaddingValues = PaddingValues(BabelTheme.spacing.md),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val shape = BabelTheme.shapes.card

    Box(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = spacing.tileMinHeight)
            .testTag("EditionStackCard")
            .clickable(onClick = onClick)
            .drawBehind {
                val offsetPx = spacing.paperStackOffset.toPx()
                if (size.width > offsetPx && size.height > offsetPx) {
                    drawRect(
                        color = colors.paperEdgeShadow,
                        topLeft = Offset(offsetPx, offsetPx),
                        size = Size(size.width - offsetPx, size.height - offsetPx),
                    )
                }
            },
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { rotationZ = stackRotationDegrees }
                .paperSheet(elevationLevel = PaperElevationLevel.Elevated, shape = shape),
            shape = shape,
            color = colors.paperElevated,
            contentColor = colors.inkPrimary,
            border = BorderStroke(spacing.hairlineRule, colors.ruleHairline),
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}
