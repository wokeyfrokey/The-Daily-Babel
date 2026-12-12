package com.dailybabel.android.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing, padding, and newspaper hairline tokens (spec 04 §3.3).
 *
 * Feature screens must reference these values; raw `dp` is forbidden there.
 */
@Immutable
data class BabelSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val hairline: Dp = 1.dp,
    val mastheadRule: Dp = 2.dp,
    val activeSocket: Dp = 2.dp
)
