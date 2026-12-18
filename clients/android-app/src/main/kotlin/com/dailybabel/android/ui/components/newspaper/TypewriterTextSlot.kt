package com.dailybabel.android.ui.components.newspaper

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import com.dailybabel.android.ui.theme.BabelTheme
import kotlinx.coroutines.delay

/**
 * Purely decorative typewriter reveal wrapper. Never delays `onClick`, TTS
 * playback, or state transitions; tapping reveals the full text immediately.
 */
@Composable
fun TypewriterTextSlot(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: TextStyle = BabelTheme.typography.microDiagnostic,
    color: Color = BabelTheme.colors.inkSecondary,
    onTapToSkip: (() -> Unit)? = null,
) {
    var visibleCount by remember(text, enabled) {
        mutableIntStateOf(if (enabled) 0 else text.length)
    }
    val delayMs = BabelTheme.motion.typewriterCharDelayMs

    LaunchedEffect(text, enabled) {
        if (!enabled) {
            visibleCount = text.length
            return@LaunchedEffect
        }
        visibleCount = 0
        for (i in 1..text.length) {
            delay(delayMs)
            visibleCount = i
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val shownText = if (visibleCount >= text.length) text else text.take(visibleCount)

    Text(
        text = shownText,
        style = style,
        color = color,
        modifier = modifier
            .testTag("TypewriterTextSlot")
            .printedTextInk()
            .then(
                if (visibleCount < text.length || onTapToSkip != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) {
                        visibleCount = text.length
                        onTapToSkip?.invoke()
                    }
                } else {
                    Modifier
                },
            ),
    )
}
