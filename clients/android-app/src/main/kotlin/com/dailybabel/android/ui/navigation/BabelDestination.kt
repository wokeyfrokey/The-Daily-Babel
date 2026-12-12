package com.dailybabel.android.ui.navigation

import android.net.Uri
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
 * NavHost pattern for THE RIP, with an optional word id.
 * Kept top-level because enum entries are constructed before the companion.
 */
const val RIP_ROUTE_PATTERN: String = "therip?itemId={itemId}"

/**
 * The five-tab shell (spec 09 §1, M3 ground-truth override).
 *
 * Tab order is intentional: Home → Script → Newspaper (center) → THE RIP →
 * Library, landing on Home. Icons are Material core placeholders; the final
 * engraved iconography lands with the illustration pass.
 */
enum class BabelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    Home("home", R.string.nav_home, Icons.Filled.Home),
    Script("script", R.string.nav_script, Icons.Filled.Create),
    Newspaper("newspaper", R.string.nav_newspaper, Icons.AutoMirrored.Filled.List),
    TheRip(RIP_ROUTE_PATTERN, R.string.nav_therip, Icons.Filled.Star),
    Library("library", R.string.nav_library, Icons.Filled.Menu);

    /**
     * Route without its optional arguments, used for bottom-bar selection.
     * `therip?itemId={itemId}` → `therip`.
     */
    val baseRoute: String
        get() = route.substringBefore('?')

    companion object {
        const val ARG_ITEM_ID: String = "itemId"

        val START: BabelDestination = Home

        /**
         * Deep-link THE RIP at a specific word (e.g. tapped in the Newspaper or
         * Library). Only a stable `itemId` string crosses the tab boundary.
         */
        fun ripRoute(itemId: String? = null): String =
            if (itemId.isNullOrBlank()) {
                TheRip.baseRoute
            } else {
                "${TheRip.baseRoute}?$ARG_ITEM_ID=${Uri.encode(itemId)}"
            }
    }
}
