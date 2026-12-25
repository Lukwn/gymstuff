package dev.appgym.ui.workout

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import dev.appgym.ui.nav.StartWorkoutRoute
import dev.appgym.ui.nav.WorkoutExerciseRoute
import dev.appgym.ui.nav.WorkoutResultsRoute
import dev.appgym.ui.nav.WorkoutRoute

fun NavGraphBuilder.workoutGraph(nav: NavController) {
    composable<StartWorkoutRoute> { StartWorkoutScreen(nav, it.toRoute()) }
    composable<WorkoutRoute> { WorkoutScreen(nav, it.toRoute<WorkoutRoute>().id) }
    composable<WorkoutExerciseRoute> { WorkoutExerciseScreen(nav, it.toRoute()) }
    composable<WorkoutResultsRoute> { WorkoutResultsScreen(nav, it.toRoute<WorkoutResultsRoute>().id) }
}
