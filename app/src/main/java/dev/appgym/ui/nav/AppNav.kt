package dev.appgym.ui.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
import dev.appgym.ui.components.LocalRailInset
import dev.appgym.ui.health.healthGraph
import dev.appgym.ui.home.homeGraph
import dev.appgym.ui.library.libraryGraph
import dev.appgym.ui.programs.programsGraph
import dev.appgym.ui.settings.settingsGraph
import dev.appgym.ui.theme.RailShellShape
import dev.appgym.ui.theme.RailTabShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.tools.toolsGraph
import dev.appgym.ui.week.weekGraph
import dev.appgym.ui.workout.RestBar
import dev.appgym.ui.workout.openWorkout
import dev.appgym.ui.workout.workoutGraph
import java.time.LocalDate
import kotlinx.coroutines.channels.ReceiveChannel

private class Tab(val route: Any, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(HomeRoute, "Inicio", Icons.Outlined.Home),
    Tab(ProgramsRoute, "Rutinas", Icons.Outlined.ViewAgenda),
    Tab(LibraryRoute, "Ejercicios", Icons.Outlined.FitnessCenter),
    Tab(ProgressRoute, "Progreso", Icons.Outlined.Insights),
    Tab(MoreRoute, "Más", Icons.Outlined.MoreHoriz),
)

/** Altura de la barra inferior de Inicio; la muesca lateral apoya justo encima en todas las secciones. */
private val RailBottomOffset = 61.dp

private fun tabOf(destination: NavDestination?) = tabs.firstOrNull { destination?.hasRoute(it.route::class) == true }

/** Navegación con muesca lateral de iconos integrada en el borde derecho y descanso común abajo. */
@Composable
fun AppNav(openWorkout: ReceiveChannel<Unit>, openWeek: ReceiveChannel<LocalDate>) {
    val nav = rememberNavController()
    val destination = nav.currentBackStackEntryAsState().value?.destination
    val current = tabOf(destination)
    val isHome = current?.route == HomeRoute

    val app = LocalContext.current.app
    val rest by app.restTimer.state.collectAsStateWithLifecycle()
    val railInset = if (current != null) 54.dp else 0.dp

    // Inicio no usa Scaffold: sin esto, sus textos heredan el negro por defecto también en oscuro.
    CompositionLocalProvider(
        LocalRailInset provides railInset,
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
    ) {
        Column(Modifier.fillMaxSize().imePadding().background(MaterialTheme.colorScheme.background)) {
            Box(
                Modifier
                    .weight(1f)
                    .then(if (rest != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)
            ) {
                NavHost(
                    navController = nav,
                    startDestination = HomeRoute,
                    modifier = Modifier.fillMaxSize(),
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
                    weekGraph(nav)
                    healthGraph(nav)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = current != null,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .then(if (rest == null) Modifier.navigationBarsPadding() else Modifier)
                        .padding(bottom = RailBottomOffset),
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    SideRail(
                        current = current,
                        flatBottom = isHome,
                        onSelect = { tab ->
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            }
            rest?.let { RestBar(it, padBottom = true) }
        }
    }

    LaunchedEffect(Unit) { for (tap in openWorkout) app.notifier.target()?.let(nav::openWorkout) }
    LaunchedEffect(Unit) {
        for (start in openWeek) nav.navigate(WeekRoute(start.toEpochDay())) { launchSingleTop = true }
    }
}

@Composable
private fun SideRail(current: Tab?, flatBottom: Boolean, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val shell = RailShellShape(flatBottom = flatBottom)
    Box(
        Modifier
            .width(52.dp)
            .clip(shell)
            .background(colors.background)
            .padding(start = 5.dp, top = 6.dp, bottom = if (flatBottom) 5.dp else 6.dp)
    ) {
        Column(Modifier.clip(shell).background(colors.surfaceContainerLow)) {
            tabs.forEachIndexed { i, tab ->
                val active = tab === current
                val first = i == 0
                val last = i == tabs.lastIndex
                val h = when {
                    first -> 54.dp
                    last -> 50.dp
                    else -> 48.dp
                }
                Box(
                    Modifier
                        .width(47.dp)
                        .height(h)
                        .clip(RailTabShape(first = first, last = last))
                        .background(if (active) gym.obi else Color.Transparent)
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .padding(top = if (first) 6.dp else 0.dp)
                        .semantics {
                            contentDescription = tab.label
                            selected = active
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = if (active) gym.onObi else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
