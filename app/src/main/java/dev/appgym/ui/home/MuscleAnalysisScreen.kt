package dev.appgym.ui.home

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.DayFull
import dev.appgym.domain.Muscle
import dev.appgym.domain.Planned
import dev.appgym.domain.missingGroups
import dev.appgym.domain.plannedSets
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.figure.MuscleBars
import dev.appgym.ui.figure.MuscleZone
import dev.appgym.ui.nav.MuscleAnalysisRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private class Analysis(val name: String?, val sets: Map<Muscle, Double>)

private fun analyze(name: String?, days: List<DayFull>) = Analysis(
    name,
    plannedSets(days.flatMap { d -> d.exercises.map { Planned(it.plan.target, it.exercise.muscle, it.exercise.secondary) } }),
)

private class AnalysisVm(app: App, route: MuscleAnalysisRoute) : ViewModel() {
    val state = if (route.dayId > 0) {
        app.db.programs().observeDay(route.dayId).map { analyze(it?.day?.name, listOfNotNull(it)) }
    } else {
        app.db.programs().observe(route.programId).map { analyze(it?.program?.name, it?.days.orEmpty()) }
    }.flowOn(Dispatchers.Default).state(null)
}

@Composable
internal fun MuscleAnalysisScreen(nav: NavController, route: MuscleAnalysisRoute) {
    val vm = appViewModel { AnalysisVm(it, route) }
    val state by vm.state.collectAsStateWithLifecycle()

    Screen("Reparto muscular", onBack = { nav.popBackStack() }, subtitle = state?.name) { padding ->
        val data = state ?: return@Screen Loading()
        if (data.sets.isEmpty()) return@Screen EmptyState(
            Icons.Outlined.FitnessCenter, "No hay ejercicios que analizar",
            "Añade ejercicios a la rutina para ver qué músculos trabaja.",
            Modifier.padding(padding),
        )
        val missing = missingGroups(data.sets)
        LazyColumn(contentPadding = padding) {
            if (missing.isNotEmpty()) item {
                Panel {
                    Text("Grupos principales sin trabajo", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        missing.joinToString { it.label },
                        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            item { MuscleZone(data.sets, Modifier.padding(top = 8.dp)) }
            item { SectionTitle("Series previstas") }
            item { MuscleBars(data.sets, Modifier.padding(bottom = 16.dp)) }
            item {
                Text(
                    "Cada serie cuenta 1 para el músculo principal y 0,5 para los secundarios. Sin objetivo de series se cuentan 3.",
                    Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
