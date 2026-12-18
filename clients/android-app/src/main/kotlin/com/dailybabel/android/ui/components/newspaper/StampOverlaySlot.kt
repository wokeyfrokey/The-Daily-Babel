package com.dailybabel.android.ui.components.newspaper

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import com.dailybabel.android.ui.components.LocalEnglishVisible
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Diegetic rubber stamp overlay (`発行済` / `PUBLISHED`, `校了`, `習得済`, `記録済`)
 * driven strictly by [isVisible] and [BabelTheme.motion.stampSlam] with an
 * optional haptic thud on transition.
 */
@Composable
fun StampOverlaySlot(
    isVisible: Boolean,
    labelJa: String,
    modifier: Modifier = Modifier,
    labelEn: String? = null,
    hapticOnStamp: Boolean = false,
    content: (@Composable () -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    var stamped by remember { mutableStateOf(false) }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            if (!stamped && hapticOnStamp) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            stamped = true
        } else {
            stamped = false
        }
    }

    if (!isVisible) return

    val scale by animateFloatAsState(
        targetValue = if (stamped) 1f else 0.7f,
        animationSpec = BabelTheme.motion.stampSlam,
        label = "stampOverlaySlam",
    )
    val showEnglish = LocalEnglishVisible.current && !labelEn.isNullOrBlank()

    Row(
        modifier = modifier
            .testTag("StampOverlaySlot")
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (content != null) {
            content()
        } else {
            BabelBadge(
                text = if (showEnglish) "$labelJa · $labelEn" else labelJa,
                tone = BabelBadgeTone.Published,
            )
        }
    }
}
