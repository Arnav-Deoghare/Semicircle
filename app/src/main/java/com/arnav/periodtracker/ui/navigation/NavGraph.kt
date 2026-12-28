package com.arnav.periodtracker.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.arnav.periodtracker.ui.screens.HomeScreen
import com.arnav.periodtracker.ui.screens.SettingsScreen
import com.arnav.periodtracker.ui.screens.StatsScreen
import com.arnav.periodtracker.viewmodel.CycleViewModel

private object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val STATS = "stats"
}

@Composable
fun SemicircleNavGraph(viewModel: CycleViewModel) {
    val navController = rememberNavController()
    // popBackStack() on Home would leave an empty screen if Back is tapped twice quickly.
    val back: () -> Unit = { navController.popBackStack(Routes.HOME, inclusive = false) }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() }
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                viewModel = viewModel,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } },
                onOpenStats = { navController.navigate(Routes.STATS) { launchSingleTop = true } }
            )
        }
        composable(Routes.SETTINGS) { SettingsScreen(viewModel = viewModel, onBack = back) }
        composable(Routes.STATS) { StatsScreen(viewModel = viewModel, onBack = back) }
    }
}
