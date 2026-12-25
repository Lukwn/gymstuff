package dev.appgym.ui.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.appgym.app
import dev.appgym.ui.body.bodyGraph
import dev.appgym.ui.components.BackMillis
import dev.appgym.ui.home.homeGraph
import dev.appgym.ui.library.libraryGraph
import dev.appgym.ui.programs.programsGraph
import dev.appgym.ui.settings.settingsGraph
import dev.appgym.ui.tools.toolsGraph
import dev.appgym.ui.workout.RestBar
import dev.appgym.ui.workout.openWorkout
import dev.appgym.ui.workout.workoutGraph
import kotlinx.coroutines.channels.ReceiveChannel

private class Tab(val route: Any, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(HomeRoute, "Inicio", Icons.Outlined.Home),
    Tab(ProgramsRoute, "Rutinas", Icons.Outlined.ViewAgenda),
    Tab(LibraryRoute, "Ejercicios", Icons.Outlined.FitnessCenter),
    Tab(ProgressRoute, "Progreso", Icons.Outlined.Insights),
    Tab(MoreRoute, "Más", Icons.Outlined.MoreHoriz),
)

private fun tabOf(destination: NavDestination?) = tabs.firstOrNull { destination?.hasRoute(it.route::class) == true }

/** La barra inferior y el descanso son comunes; cada pantalla pone su propio Scaffold (ver [dev.appgym.ui.components.Screen]). */
@Composable
fun AppNav(openWorkout: ReceiveChannel<Unit>) {
    val nav = rememberNavController()
    val destination = nav.currentBackStackEntryAsState().value?.destination
    val current = tabOf(destination)

    val app = LocalContext.current.app
    val rest by app.restTimer.state.collectAsStateWithLifecycle()
    // Quien quede abajo del todo (pestañas, descanso o la propia pantalla) respeta la barra del sistema.
    val covered = current != null || rest != null

    Column(Modifier.fillMaxSize().imePadding().background(MaterialTheme.colorScheme.background)) {
        NavHost(
            navController = nav,
            startDestination = HomeRoute,
            modifier = if (covered) Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars) else Modifier.weight(1f),
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
            // Tocar una pestaña también es un pop: se funde; volver de una pantalla la saca por la derecha.
            popEnterTransition = { if (tabOf(initialState.destination) != null) fadeIn() else EnterTransition.None },
            popExitTransition = {
                if (tabOf(initialState.destination) != null) fadeOut() else slideOutHorizontally(tween(BackMillis)) { it }
            },
            // Con gesto lo pinta BackLayer.
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.KeepUntilTransitionsFinished },
        ) {
            homeGraph(nav)
            programsGraph(nav)
            libraryGraph(nav)
            workoutGraph(nav)
            bodyGraph(nav)
            toolsGraph(nav)
            settingsGraph(nav)
        }
        rest?.let { RestBar(it, padBottom = current == null) }
        AnimatedVisibility(current != null) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = tab === current,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, null) },
                        label = { Text(tab.label, maxLines = 1) },
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) { for (tap in openWorkout) app.notifier.target()?.let(nav::openWorkout) }
}
