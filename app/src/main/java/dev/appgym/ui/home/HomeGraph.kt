package dev.appgym.ui.home

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.HistoryRoute
import dev.appgym.ui.nav.HomeRoute
import dev.appgym.ui.nav.MuscleAnalysisRoute
import dev.appgym.ui.nav.ProgressRoute
import dev.appgym.ui.nav.StatisticsRoute

fun NavGraphBuilder.homeGraph(nav: NavController) {
    composable<HomeRoute> { HomeScreen(nav) }
    composable<ProgressRoute> { ProgressScreen(nav) }
    composable<HistoryRoute> { HistoryScreen(nav) }
    composable<StatisticsRoute> { StatisticsScreen(nav) }
    composable<ExerciseStatsRoute> { ExerciseStatsScreen(nav, it.toRoute<ExerciseStatsRoute>().exerciseId) }
    composable<MuscleAnalysisRoute> { MuscleAnalysisScreen(nav, it.toRoute()) }
}
