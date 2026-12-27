package dev.appgym.ui.health

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import dev.appgym.ui.nav.HealthRoute
import dev.appgym.ui.nav.composable

fun NavGraphBuilder.healthGraph(nav: NavController) {
    composable<HealthRoute> { HealthScreen(onBack = { nav.popBackStack() }) }
}
