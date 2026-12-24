package com.dailybabel.android.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dailybabel.android.ui.components.BabelArtworkIcon
import com.dailybabel.android.ui.home.HomeScreen
import com.dailybabel.android.ui.library.LibraryScreen
import com.dailybabel.android.ui.navigation.BabelDestination
import com.dailybabel.android.ui.navigation.RIP_ROUTE_PATTERN
import com.dailybabel.android.ui.newspaper.NewspaperScreen
import com.dailybabel.android.ui.script.ScriptScreen
import com.dailybabel.android.ui.therip.TheRipScreen
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Root navigation shell for the five desk tabs (M3/M4).
 *
 * This is the single place allowed to reference all five feature tabs. The tabs
 * themselves never import each other: cross-loop coordination is reduced to a
 * stable `itemId: String` passed down from here into THE RIP.
 */
@Composable
fun BabelAppRoot(
    navController: NavHostController = rememberNavController()
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.dailybabel.android.ui.components.SupportTierStore.init(context)
    }
    val supportTier by com.dailybabel.android.ui.components.SupportTierStore.tier.collectAsState()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentBaseRoute = backStackEntry?.destination?.route
        ?.substringBefore('?')
        ?: BabelDestination.START.baseRoute

    androidx.compose.runtime.CompositionLocalProvider(
        com.dailybabel.android.ui.components.LocalSupportTier provides supportTier,
    ) {
    Scaffold(
        containerColor = BabelTheme.colors.paperBase,
        bottomBar = {
            NavigationBar(
                containerColor = BabelTheme.colors.paperElevated,
                contentColor = BabelTheme.colors.inkPrimary
            ) {
                BabelDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentBaseRoute == destination.baseRoute,
                        onClick = {
                            navController.navigate(destination.baseRoute) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            BabelArtworkIcon(
                                slot = destination.artworkSlot,
                                contentDescription = stringResource(destination.labelRes),
                                tint = androidx.compose.material3.LocalContentColor.current,
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(destination.labelRes),
                                style = BabelTheme.typography.chromeLabel,
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            // Figma 43:401: selected tab paints dark ink over the
                            // mid-orange pill so the glyph reads in both palettes
                            // (brandOrange50 was invisible on Dark Ink).
                            selectedIconColor = BabelTheme.colors.paperElevated,
                            selectedTextColor = BabelTheme.colors.inkPrimary,
                            indicatorColor = BabelTheme.colors.brandOrange200,
                            unselectedIconColor = BabelTheme.colors.inkSecondary,
                            unselectedTextColor = BabelTheme.colors.inkMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BabelDestination.START.baseRoute,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(BabelDestination.Home.baseRoute) {
                HomeScreen(
                    onOpenEdition = { navController.navigate(BabelDestination.Newspaper.baseRoute) },
                    onOpenTheRip = { navController.navigate(BabelDestination.TheRip.baseRoute) },
                    onOpenScript = { navController.navigate(BabelDestination.Script.baseRoute) },
                )
            }
            composable(BabelDestination.Script.baseRoute) {
                ScriptScreen()
            }
            composable(BabelDestination.Newspaper.baseRoute) {
                NewspaperScreen(
                    onInspectWord = { itemId ->
                        navController.navigate(BabelDestination.ripRoute(itemId))
                    }
                )
            }
            composable(
                route = RIP_ROUTE_PATTERN,
                arguments = listOf(
                    navArgument(BabelDestination.ARG_ITEM_ID) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { entry ->
                TheRipScreen(
                    initialItemId = entry.arguments?.getString(BabelDestination.ARG_ITEM_ID)
                )
            }
            composable(BabelDestination.Library.baseRoute) {
                LibraryScreen(
                    onInspectWord = { itemId ->
                        navController.navigate(BabelDestination.ripRoute(itemId))
                    }
                )
            }
        }
    }
    }
}
