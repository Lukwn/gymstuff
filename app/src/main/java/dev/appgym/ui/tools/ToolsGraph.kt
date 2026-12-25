package dev.appgym.ui.tools

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import dev.appgym.ui.nav.CalculatorsRoute
import dev.appgym.ui.nav.IntervalTimerRoute
import dev.appgym.ui.nav.StopwatchRoute
import dev.appgym.ui.nav.composable

fun NavGraphBuilder.toolsGraph(nav: NavController) {
    composable<StopwatchRoute> { StopwatchScreen(nav) }
    composable<IntervalTimerRoute> { IntervalTimerScreen(nav) }
    composable<CalculatorsRoute> { CalculatorsScreen(nav) }
}
