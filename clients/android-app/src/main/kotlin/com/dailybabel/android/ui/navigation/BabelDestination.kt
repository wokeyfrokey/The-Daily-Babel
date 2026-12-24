package com.dailybabel.android.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import com.dailybabel.android.R
import com.dailybabel.android.ui.components.BabelArtwork

/**
 * NavHost pattern for THE RIP, with an optional word id.
 * Kept top-level because enum entries are constructed before the companion.
 */
const val RIP_ROUTE_PATTERN: String = "therip?itemId={itemId}"

/**
 * The five-tab shell (spec 09 §1, M3 ground-truth override).
 *
 * Tab order is intentional: Home → Script → Newspaper (center) → THE RIP →
 * Library, landing on Home. Each tab carries a `BabelArtwork` slot name so the
 * engraved ink iconography can be swapped in per-slot without touching call
 * sites (procedural splat fallback until the Figma exports land).
 */
enum class BabelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val artworkSlot: String
) {
    Home("home", R.string.nav_home, BabelArtwork.NAV_HOME),
    Script("script", R.string.nav_script, BabelArtwork.NAV_SCRIPT),
    Newspaper("newspaper", R.string.nav_newspaper, BabelArtwork.NAV_NEWSPAPER),
    TheRip(RIP_ROUTE_PATTERN, R.string.nav_therip, BabelArtwork.NAV_RIP),
    Library("library", R.string.nav_library, BabelArtwork.NAV_LIBRARY);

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
