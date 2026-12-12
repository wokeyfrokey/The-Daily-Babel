package com.dailybabel.android.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Editorial shapes (spec 04 §3.3): crisp print corners, with a dedicated
 * `tornPaper` slot so THE RIP clipping treatment can be swapped in one place.
 */
@Immutable
data class BabelShapes(
    val card: Shape = RoundedCornerShape(2.dp),
    val tile: Shape = RoundedCornerShape(4.dp),
    val sheet: Shape = RoundedCornerShape(4.dp),
    // TODO(M3): replace with a custom GenericShape jagged/torn edge for THE RIP.
    val tornPaper: Shape = RoundedCornerShape(2.dp)
)
