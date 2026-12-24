package com.dailybabel.android.ui.components.newspaper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Non-interactive physical desk / newsstand mat behind all moving paper sheets.
 *
 * Keeps the background surface strictly separate from interactive paper cards
 * and drag hitboxes.
 */
@Composable
fun DeskMatSurface(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BabelTheme.colors.deskMatBase)
            .deskMatTextureOverlay()
            .testTag("DeskMatSurface"),
        content = content,
    )
}
