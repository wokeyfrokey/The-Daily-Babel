package com.dailybabel.android.ui.components.primitives

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import com.dailybabel.android.ui.theme.BabelTheme

/** Semantic intent of a [BabelBadge]. */
enum class BabelBadgeTone { Tier, Section, Published, Error, Hint, Neutral }

/**
 * JLPT tier chip, section tag, and "Published" ink stamp (spec 04 §2).
 *
 * `Published` renders as an outlined stamp in the stamp-green ink so a completed
 * edition reads as physically stamped in the archive.
 */
@Composable
fun BabelBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: BabelBadgeTone = BabelBadgeTone.Tier
) {
    val colors = BabelTheme.colors
    val spacing = BabelTheme.spacing

    val container: Color
    val content: Color
    val border: BorderStroke?
    when (tone) {
        BabelBadgeTone.Tier -> {
            container = colors.inkPrimary
            content = colors.paperBase
            border = null
        }
        BabelBadgeTone.Section -> {
            container = colors.paperSubtle
            content = colors.inkSecondary
            border = BorderStroke(spacing.badgeBorder, colors.inkHairline)
        }
        BabelBadgeTone.Published -> {
            container = Color.Transparent
            content = colors.stampGreen
            border = BorderStroke(spacing.activeSocket, colors.stampGreen)
        }
        BabelBadgeTone.Error -> {
            container = Color.Transparent
            content = colors.redPenAccent
            border = BorderStroke(spacing.badgeBorder, colors.redPenAccent)
        }
        BabelBadgeTone.Hint -> {
            container = Color.Transparent
            content = colors.hintAmber
            border = BorderStroke(spacing.badgeBorder, colors.hintAmber)
        }
        BabelBadgeTone.Neutral -> {
            container = colors.paperSubtle
            content = colors.inkSecondary
            border = null
        }
    }

    Surface(
        modifier = modifier,
        shape = BabelTheme.shapes.stamp,
        color = container,
        contentColor = content,
        border = border
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(
                horizontal = spacing.sm,
                vertical = spacing.xs
            ),
            style = BabelTheme.typography.stampLabel,
            color = content,
            textAlign = TextAlign.Center
        )
    }
}
