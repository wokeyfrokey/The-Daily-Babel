package com.dailybabel.android.ui.components.slots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Artist-open slots (spec UI-UX Master §2).
 *
 * Each slot is a pure layout hook with no colors, dp/sp values, or motion of its
 * own: the artist drops in portraits, stamps, and masthead art without touching
 * gameplay logic, `BabelTheme` tokens, or the StateHolders.
 */

/** Reserved box for a character portrait or expression sprite. */
@Composable
fun CharacterPortraitSlot(
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier, contentAlignment = contentAlignment) {
        content()
    }
}

/** Reserved row for a stamp/badge cluster or a custom stamped seal. */
@Composable
fun StampBadgeSlot(
    modifier: Modifier = Modifier,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit
) {
    Row(modifier = modifier, verticalAlignment = verticalAlignment) {
        content()
    }
}

/** Reserved column for the newsprint masthead (art, rules, brand block). */
@Composable
fun NewsprintHeaderSlot(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier, horizontalAlignment = horizontalAlignment) {
        content()
    }
}
