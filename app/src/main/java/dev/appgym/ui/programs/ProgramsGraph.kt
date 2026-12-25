package dev.appgym.ui.programs

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import dev.appgym.ui.nav.DayRoute
import dev.appgym.ui.nav.PlanExerciseRoute
import dev.appgym.ui.nav.ProgramEditRoute
import dev.appgym.ui.nav.ProgramRoute
import dev.appgym.ui.nav.ProgramsRoute

fun NavGraphBuilder.programsGraph(nav: NavController) {
    composable<ProgramsRoute> { ProgramsScreen(nav) }
    composable<ProgramRoute> { ProgramScreen(nav, it.toRoute<ProgramRoute>().id) }
    composable<ProgramEditRoute> { ProgramEditScreen(nav, it.toRoute<ProgramEditRoute>().id) }
    composable<DayRoute> { DayScreen(nav, it.toRoute<DayRoute>().id) }
    composable<PlanExerciseRoute> { PlanExerciseScreen(nav, it.toRoute<PlanExerciseRoute>().id) }
}
