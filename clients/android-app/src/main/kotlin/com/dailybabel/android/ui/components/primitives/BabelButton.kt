package com.dailybabel.android.ui.components.primitives

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import com.dailybabel.android.ui.theme.BabelTheme

/** Visual weight of a [BabelButton]. */
enum class BabelButtonTone {
    Ink,
    Outline,
    RedPen,
    Stamp,

    /** Primary CTA — brand-orange spot ink (Figma moodboard: orange = CTA). */
    Cta,

    /** Audio/listen chip — teal spot ink wash (Figma moodboard: teal = listen). */
    Listen,
}

/**
 * Tactile ink-press button (spec 04 §5).
 *
 * The press feedback uses the centralized [com.dailybabel.android.ui.theme.BabelMotion.tileLift]
 * spring, so every primary action in the app feels identical.
 */
@Composable
fun BabelButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: BabelButtonTone = BabelButtonTone.Ink,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = BabelTheme.motion.tileLift,
        label = "babelButtonPress"
    )

    val container: Color
    val content: Color
    val border: BorderStroke?
    when (tone) {
        BabelButtonTone.Ink -> {
            container = colors.inkPrimary
            content = colors.paperBase
            border = null
        }
        BabelButtonTone.Outline -> {
            container = Color.Transparent
            content = colors.inkPrimary
            border = BorderStroke(spacing.hairline, colors.inkHairline)
        }
        BabelButtonTone.RedPen -> {
            container = colors.redPenAccent
            content = colors.paperElevated
            border = null
        }
        BabelButtonTone.Stamp -> {
            container = colors.stampGreen
            content = colors.paperElevated
            border = null
        }
        BabelButtonTone.Cta -> {
            container = colors.brandOrange500
            content = colors.paperElevated
            border = null
        }
        BabelButtonTone.Listen -> {
            container = colors.brandTeal50
            content = colors.brandTeal700
            border = BorderStroke(spacing.hairline, colors.brandTeal500)
        }
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .defaultMinSize(minHeight = spacing.controlHeight)
            .scale(scale),
        enabled = enabled,
        shape = BabelTheme.shapes.tile,
        color = container,
        contentColor = content,
        border = border,
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = spacing.md,
                vertical = spacing.sm
            ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            leadingIcon?.let { icon ->
                icon()
                Spacer(Modifier.size(spacing.sm))
            }
            Text(
                text = label,
                style = BabelTheme.typography.chromeLabel,
                maxLines = 1,
                color = content
            )
        }
    }
}
