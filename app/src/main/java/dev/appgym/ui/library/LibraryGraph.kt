package dev.appgym.ui.library

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import dev.appgym.domain.Muscle
import dev.appgym.ui.nav.ExerciseEditRoute
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.nav.LibraryRoute
import dev.appgym.ui.nav.composable

fun NavGraphBuilder.libraryGraph(nav: NavController) {
    composable<LibraryRoute> { LibraryScreen(nav) }
    composable<ExercisePickerRoute> { ExercisePickerScreen(nav, it.toRoute<ExercisePickerRoute>(), it.savedStateHandle) }
    composable<ExerciseRoute> { ExerciseScreen(nav, it.toRoute<ExerciseRoute>().id) }
    composable<ExerciseEditRoute> {
        val state = it.savedStateHandle
        ExerciseEditScreen(
            nav,
            it.toRoute<ExerciseEditRoute>().id,
            state.get<String>(NEW_NAME_KEY).orEmpty(),
            state.get<String>(NEW_MUSCLE_KEY)?.let(Muscle::valueOf),
            state,
        )
    }
    composable<IllustrationRoute> { IllustrationScreen(nav, it.toRoute<IllustrationRoute>()) }
}

/** Nombre propuesto para el ejercicio nuevo (lo buscado sin resultados). */
internal const val NEW_NAME_KEY = "newExerciseName"

/** Músculo propuesto para el ejercicio nuevo (el que se estaba mirando). */
internal const val NEW_MUSCLE_KEY = "newExerciseMuscle"

/** Id del ejercicio recién creado, que se devuelve a la selección. */
internal const val CREATED_KEY = "createdExercise"

internal fun NavController.createExercise(name: String, muscle: Muscle?) {
    navigate(ExerciseEditRoute())
    currentBackStackEntry?.savedStateHandle?.set(NEW_NAME_KEY, name)
    currentBackStackEntry?.savedStateHandle?.set(NEW_MUSCLE_KEY, muscle?.name)
}
