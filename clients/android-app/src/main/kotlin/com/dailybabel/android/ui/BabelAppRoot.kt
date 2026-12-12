package com.dailybabel.android.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dailybabel.android.ui.home.HomeScreen
import com.dailybabel.android.ui.library.LibraryScreen
import com.dailybabel.android.ui.navigation.BabelDestination
import com.dailybabel.android.ui.newspaper.NewspaperScreen
import com.dailybabel.android.ui.script.ScriptLabScreen
import com.dailybabel.android.ui.therip.TheRipScreen
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Root navigation shell — Milestone 0 skeleton only.
 *
 * This is the single place allowed to reference all five feature tabs. The tabs
 * themselves must never import each other (spec 09 §1); cross-loop coordination
 * happens through `shared/` repositories in later milestones.
 */
@Composable
fun BabelAppRoot(
    navController: NavHostController = rememberNavController()
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: BabelDestination.START.route

    Scaffold(
        containerColor = BabelTheme.colors.paperBase,
        bottomBar = {
            NavigationBar(
                containerColor = BabelTheme.colors.paperElevated,
                contentColor = BabelTheme.colors.inkPrimary
            ) {
                BabelDestination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = stringResource(destination.labelRes)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(destination.labelRes),
                                style = BabelTheme.typography.uiLabel
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BabelTheme.colors.inkPrimary,
                            selectedTextColor = BabelTheme.colors.inkPrimary,
                            indicatorColor = BabelTheme.colors.paperSubtle,
                            unselectedIconColor = BabelTheme.colors.inkSecondary,
                            unselectedTextColor = BabelTheme.colors.inkSecondary
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = BabelDestination.START.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(BabelDestination.Home.route) { HomeScreen() }
            composable(BabelDestination.Script.route) { ScriptLabScreen() }
            composable(BabelDestination.Newspaper.route) { NewspaperScreen() }
            composable(BabelDestination.TheRip.route) { TheRipScreen() }
            composable(BabelDestination.Library.route) { LibraryScreen() }
        }
    }
}
