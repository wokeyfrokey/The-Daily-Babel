package com.dailybabel.android.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector
import com.dailybabel.android.R

/**
 * Structural navigation skeleton only (Milestone 0).
 *
 * Tab order is intentional: Home → Script → Newspaper (center) → THE RIP → Library.
 * Icons are Material core placeholders; final iconography lands in Milestone 3.
 */
enum class BabelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    Home("home", R.string.nav_home, Icons.Filled.Home),
    Script("script", R.string.nav_script, Icons.Filled.Create),
    Newspaper("newspaper", R.string.nav_newspaper, Icons.AutoMirrored.Filled.List),
    TheRip("therip", R.string.nav_therip, Icons.Filled.Star),
    Library("library", R.string.nav_library, Icons.Filled.Menu);

    companion object {
        val START: BabelDestination = Home
    }
}
