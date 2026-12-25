package dev.appgym.ui.workout

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import dev.appgym.timer.WorkoutTarget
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

/** Va al ejercicio en curso. Si su pantalla ya está abierta no la recrea: puede haber una serie a medio rellenar. */
fun NavController.openWorkout(target: WorkoutTarget) {
    val open = runCatching { getBackStackEntry<WorkoutExerciseRoute>().toRoute<WorkoutExerciseRoute>() }.getOrNull()
    if (open?.workoutId == target.workoutId && target.viewed) {
        popBackStack(open, inclusive = false)
        return
    }
    val workout = WorkoutRoute(target.workoutId)
    navigate(workout) {
        popUpTo(workout)
        launchSingleTop = true
    }
    target.entryId?.let { navigate(WorkoutExerciseRoute(target.workoutId, it)) }
}
