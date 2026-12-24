package com.dailybabel.android.ui.components.primitives

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.dailybabel.android.ui.components.RubyStackedText
import com.dailybabel.android.ui.theme.BabelTheme

/** Socket state of a Typesetter word tile. */
enum class WordTileSocket { None, Empty, Valid, Rejected, Hinted }

/**
 * Draggable Typesetter Tray tile with a stem-socket indicator (spec 04 §2).
 *
 * The drag gesture itself lives in the minigame (it needs the tray geometry);
 * this primitive owns how a tile *looks* while idle, lifted, and snapped.
 */
@Composable
fun BabelWordTile(
    text: String,
    modifier: Modifier = Modifier,
    reading: String = "",
    socket: WordTileSocket = WordTileSocket.None,
    raised: Boolean = false,
    selected: Boolean = false,
    dense: Boolean = false,
    enabled: Boolean = true,
    textStyle: TextStyle = BabelTheme.typography.wordTile,
    onClick: (() -> Unit)? = null
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val shape = BabelTheme.shapes.tile
    val lift by animateFloatAsState(
        targetValue = if (raised) 1f else 0f,
        animationSpec = BabelTheme.motion.tileLift,
        label = "wordTileElevation"
    )
    val scale by animateFloatAsState(
        targetValue = if (raised) 1.04f else 1f,
        animationSpec = BabelTheme.motion.tileLift,
        label = "wordTileScale"
    )

    val borderColor = when (socket) {
        WordTileSocket.Valid -> colors.stampGreen
        WordTileSocket.Rejected -> colors.redPenAccent
        WordTileSocket.Hinted -> colors.hintAmber
        WordTileSocket.Empty, WordTileSocket.None -> colors.inkHairline
    }
    val borderWidth = when (socket) {
        WordTileSocket.Valid, WordTileSocket.Rejected, WordTileSocket.Hinted ->
            spacing.activeSocket
        WordTileSocket.Empty, WordTileSocket.None ->
            if (selected) spacing.activeSocket else spacing.hairline
    }
    // Figma LetterBlockTile states: Selected = brand-orange wash + 500 edge;
    // Mismatch = red pen; Solved = stamp green.
    val container = if (selected) colors.brandOrange50 else colors.paperElevated
    val outline = if (selected && socket == WordTileSocket.None) {
        colors.brandOrange500
    } else {
        borderColor
    }

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(
                horizontal = if (dense) spacing.sm else spacing.md,
                vertical = spacing.sm
            ),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RubyStackedText(
                base = text,
                reading = reading,
                baseStyle = textStyle,
                color = if (enabled) colors.inkPrimary else colors.inkSecondary,
            )
            // Figma component sheet: solved sockets stamp a check, mismatched
            // sockets a red cross; the remaining states keep the plain dot.
            when (socket) {
                WordTileSocket.Valid, WordTileSocket.Rejected -> Text(
                    text = if (socket == WordTileSocket.Valid) "✓" else "✗",
                    style = BabelTheme.typography.furiganaRuby,
                    color = borderColor,
                )
                WordTileSocket.None -> Unit
                else -> Box(
                    modifier = Modifier
                        .size(spacing.socketIndicator)
                        .background(borderColor, CircleShape)
                )
            }
        }
    }

    val sharedModifier = modifier
        .defaultMinSize(minHeight = spacing.tileMinHeight)
        .scale(scale)
        .then(
            if (raised) {
                Modifier.border(
                    width = spacing.hairline,
                    color = colors.inkHairline.copy(alpha = 0.4f),
                    shape = shape
                )
            } else {
                Modifier
            }
        )

    if (onClick == null) {
        Surface(
            modifier = sharedModifier,
            shape = shape,
            color = container,
            contentColor = colors.inkPrimary,
            shadowElevation = spacing.xs * lift,
            border = BorderStroke(borderWidth, outline)
        ) {
            content()
        }
    } else {
        Surface(
            onClick = onClick,
            modifier = sharedModifier.semantics { contentDescription = text },
            enabled = enabled,
            shape = shape,
            color = container,
            contentColor = colors.inkPrimary,
            shadowElevation = spacing.xs * lift,
            border = BorderStroke(borderWidth, outline)
        ) {
            content()
        }
    }
}

