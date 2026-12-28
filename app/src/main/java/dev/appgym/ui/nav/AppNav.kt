package dev.appgym.ui.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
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
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.health.healthGraph
import dev.appgym.ui.home.homeGraph
import dev.appgym.ui.library.libraryGraph
import dev.appgym.ui.programs.programsGraph
import dev.appgym.ui.settings.settingsGraph
import dev.appgym.ui.theme.gym
import dev.appgym.ui.tools.toolsGraph
import dev.appgym.ui.week.weekGraph
import dev.appgym.ui.workout.RestBar
import dev.appgym.ui.workout.openWorkout
import dev.appgym.ui.workout.workoutGraph
import java.time.LocalDate
import kotlinx.coroutines.channels.ReceiveChannel

private class Tab(val route: Any, val label: String)

private val tabs = listOf(
    Tab(HomeRoute, "Inicio"),
    Tab(ProgramsRoute, "Rutinas"),
    Tab(LibraryRoute, "Ejercicios"),
    Tab(ProgressRoute, "Progreso"),
    Tab(MoreRoute, "Más"),
)

private fun tabOf(destination: NavDestination?) = tabs.firstOrNull { destination?.hasRoute(it.route::class) == true }

/** Navegación con las secciones escritas abajo y el descanso común encima. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppNav(openWorkout: ReceiveChannel<Unit>, openWeek: ReceiveChannel<LocalDate>) {
    val nav = rememberNavController()
    val destination = nav.currentBackStackEntryAsState().value?.destination
    val current = tabOf(destination)

    val app = LocalContext.current.app
    val rest by app.restTimer.state.collectAsStateWithLifecycle()
    // Con el teclado abierto la barra solo quitaría sitio a lo que se escribe.
    val showBar = current != null && !WindowInsets.isImeVisible

    // Inicio no usa Scaffold: sin esto, sus textos heredan el negro por defecto también en oscuro.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.fillMaxSize().imePadding().background(MaterialTheme.colorScheme.background)) {
            // Los márgenes de la navegación del sistema se los queda lo último que haya abajo.
            Box(
                Modifier
                    .weight(1f)
                    .then(if (rest != null || showBar) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)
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
            }
            rest?.let { RestBar(it, padBottom = !showBar) }
            if (showBar) NavBar(current) { tab ->
                nav.navigate(tab.route) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    LaunchedEffect(Unit) { for (tap in openWorkout) app.notifier.target()?.let(nav::openWorkout) }
    LaunchedEffect(Unit) {
        for (start in openWeek) nav.navigate(WeekRoute(start.toEpochDay())) { launchSingleTop = true }
    }
}

/** Las cinco palabras de las secciones; el ancho que sobra se reparte por igual entre ellas. */
@Composable
private fun NavBar(current: Tab?, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    // Cinco palabras han de caber en un móvil, también con la letra grande.
    val size = with(LocalDensity.current) { min(21.sp.toDp(), 24.dp).toSp() }
    Layout(
        content = {
            tabs.forEach { tab ->
                val active = tab === current
                Box(
                    Modifier
                        .selectable(active, role = Role.Tab) { onSelect(tab) }
                        .drawBehind { if (active) drawRect(gym.obi, size = Size(this.size.width, 4.dp.toPx())) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tab.label,
                        color = if (active) colors.onBackground else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = size, lineHeight = size),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth().background(colors.background).ruleTop(colors.outlineVariant).navigationBarsPadding(),
    ) { words, constraints ->
        val natural = words.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val width = constraints.maxWidth
        val spare = width - natural.sum()
        val height = 56.dp.roundToPx()
        var used = 0
        val cells = words.mapIndexed { i, word ->
            // La última se queda con los píxeles del redondeo; si no caben, todas encogen a la vez.
            val cell = when {
                i == words.lastIndex -> width - used
                spare >= 0 -> natural[i] + spare / words.size
                else -> natural[i] * width / natural.sum()
            }.coerceAtLeast(0)
            used += cell
            word.measure(Constraints.fixed(cell, height))
        }
        layout(width, height) {
            var x = 0
            cells.forEach {
                it.placeRelative(x, 0)
                x += it.width
            }
        }
    }
}
