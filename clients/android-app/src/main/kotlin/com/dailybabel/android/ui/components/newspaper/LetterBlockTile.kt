package com.dailybabel.android.ui.components.newspaper

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import com.dailybabel.android.ui.components.primitives.BabelWordTile
import com.dailybabel.android.ui.components.primitives.WordTileSocket
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Movable / tappable letterpress block wrapper decoupling Figma visual frame
 * from touch & drag hitboxes (`BabelWordTile`).
 */
@Composable
fun LetterBlockTile(
    text: String,
    modifier: Modifier = Modifier,
    reading: String = "",
    isDragging: Boolean = false,
    isPlaced: Boolean = false,
    isError: Boolean = false,
    isHinted: Boolean = false,
    selected: Boolean = false,
    dense: Boolean = false,
    enabled: Boolean = true,
    textStyle: TextStyle = BabelTheme.typography.wordTile,
    onClick: (() -> Unit)? = null,
    anatomySlot: (@Composable () -> Unit)? = null,
) {
    val socket = when {
        isError -> WordTileSocket.Rejected
        isPlaced -> WordTileSocket.Valid
        isHinted -> WordTileSocket.Hinted
        else -> WordTileSocket.None
    }
    Column(
        modifier = modifier.testTag("LetterBlockTile"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BabelWordTile(
            text = text,
            reading = reading,
            modifier = Modifier.printedTextInk(enabled = !isDragging),
            socket = socket,
            raised = isDragging,
            selected = selected,
            dense = dense,
            enabled = enabled,
            textStyle = textStyle,
            onClick = onClick,
        )
        if (anatomySlot != null) {
            Spacer(Modifier.height(BabelTheme.spacing.xs))
            anatomySlot()
        }
    }
}
