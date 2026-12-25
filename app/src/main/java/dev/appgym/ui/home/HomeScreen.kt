package dev.appgym.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import dev.appgym.App
import dev.appgym.data.db.DayFull
import dev.appgym.data.db.Workout
import dev.appgym.domain.DoneRef
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import dev.appgym.domain.Period
import dev.appgym.domain.PlanRef
import dev.appgym.domain.Totals
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.bySeries
import dev.appgym.domain.isWork
import dev.appgym.domain.muscleSets
import dev.appgym.domain.suggestedDay
import dev.appgym.domain.totals
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MuscleMap
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ProgramsRoute
import dev.appgym.ui.nav.StartWorkoutRoute
import dev.appgym.ui.nav.StatisticsRoute
import dev.appgym.ui.nav.WorkoutRoute
import dev.appgym.ui.workout.rememberNow
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn

private class Suggestion(val program: String, val day: DayFull)

private class HomeData(
    val active: Workout?,
    val suggestion: Suggestion?,
    val days: Map<LocalDate, List<WorkoutItem>>,
    val unit: WeightUnit,
    val firstDay: Int,
)

private class PeriodData(
    val period: Period,
    val now: Totals,
    val before: Totals?,
    val muscles: Map<Muscle, Double>,
)

private class HomeVm(app: App) : ViewModel() {
    val period = MutableStateFlow(Period.WEEK)

    /** Entrenos y series, leídos una sola vez para la pantalla entera. */
    private val log = combine(app.db.workouts().headers(), app.db.workouts().setRows()) { headers, rows ->
        workoutItems(headers, rows) to rows
    }.flowOn(Dispatchers.Default).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    val state = combine(log, app.db.programs().all(), app.settings.state) { (items, _), programs, settings ->
        val done = items.filter { it.workout.status == WorkoutStatus.DONE }
        val dayId = suggestedDay(
            programs.map { p -> PlanRef(p.program.id, p.days.map { it.day.id }) },
            done.map { DoneRef(it.workout.programId, it.workout.dayId) },
        )
        HomeData(
            active = items.firstOrNull { it.workout.status == WorkoutStatus.ACTIVE }?.workout,
            suggestion = programs.firstNotNullOfOrNull { p ->
                p.days.firstOrNull { it.day.id == dayId }?.let { Suggestion(p.program.name, it) }
            },
            days = items.groupBy { it.session.date },
            unit = settings.weightUnit,
            firstDay = settings.firstDayOfWeek,
        )
    }.flowOn(Dispatchers.Default).state(null)

    val summary = combine(log, period) { (items, rows), period ->
        val today = LocalDate.now()
        val range = period.range(today)
        val previous = period.previous(today)
        val sessions = items.doneSessions
        val ids = sessions.filter { range == null || it.date in range }.mapTo(HashSet()) { it.id }
        PeriodData(
            period = period,
            now = totals(sessions.filter { it.id in ids }),
            before = previous?.let { r -> totals(sessions.filter { it.date in r }) },
            muscles = muscleSets(rows.filter { it.isWork && it.workoutId in ids }.bySeries().map { it.first().muscle to it.first().secondary }),
        )
    }.flowOn(Dispatchers.Default).state(null)
}

@Composable
internal fun HomeScreen(nav: NavController) {
    val vm = appViewModel { HomeVm(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var selected by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }

    Screen("Inicio") { padding ->
        val data = state ?: return@Screen Loading()
        val date = LocalDate.ofEpochDay(selected)
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Hero(nav, data) }
            item { Spacer(Modifier.height(8.dp)) }
            item {
                Calendar(
                    YearMonth.parse(month), date, data.firstDay, data.days,
                    onMonth = {
                        month = it.toString()
                        val today = LocalDate.now()
                        selected = (if (YearMonth.from(today) == it) today else it.atDay(1)).toEpochDay()
                    },
                    onDay = { selected = it.toEpochDay() },
                )
            }
            item { SectionTitle(Fmt.date(Fmt.startOfDay(date), "EEEE, d 'de' MMMM").replaceFirstChar { it.uppercase(Fmt.locale) }) }
            items(data.days[date].orEmpty(), key = { it.workout.id }) { WorkoutRow(nav, it, data.unit) }
            item {
                val today = LocalDate.now()
                TextButton(
                    {
                        val at = date.atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        nav.navigate(StartWorkoutRoute(dateMillis = at))
                    },
                    Modifier.padding(horizontal = 8.dp),
                ) {
                    Icon(Icons.Outlined.Add, null)
                    Text(
                        when {
                            date < today -> "Apuntar entreno"
                            date > today -> "Planificar entreno"
                            else -> "Añadir entreno"
                        },
                        Modifier.padding(start = 8.dp),
                    )
                }
            }
            summary?.let { s ->
                item { SectionTitle("Resumen", action = "Ver estadísticas") { nav.navigate(StatisticsRoute) } }
                item { ChipRow(Period.entries, { it == s.period }, { it.label }, { vm.period.value = it }) }
                item { SummaryPanel(s, data.unit) }
                item { MusclePanel(s.muscles) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** La tarjeta principal: seguir el entreno en curso, empezar el que toca o crear una rutina. */
@Composable
private fun Hero(nav: NavController, data: HomeData) {
    val colors = MaterialTheme.colorScheme
    val active = data.active
    val suggestion = data.suggestion
    Panel(color = colors.primaryContainer, padding = PaddingValues(20.dp)) {
        when {
            active != null -> {
                val now by rememberNow(1000)
                Text("Entreno en curso", style = MaterialTheme.typography.labelLarge)
                Text(active.name, style = MaterialTheme.typography.headlineMedium)
                Text(Fmt.clock((now - active.startedAt) / 1000), style = MaterialTheme.typography.displayLarge)
                HeroButton("Continuar") { nav.navigate(WorkoutRoute(active.id)) }
            }
            suggestion != null -> {
                Text("Siguiente · ${suggestion.program}", style = MaterialTheme.typography.labelLarge)
                Text(suggestion.day.day.name, style = MaterialTheme.typography.headlineLarge)
                val exercises = suggestion.day.exercises
                Column(Modifier.padding(top = 8.dp)) {
                    exercises.take(6).forEach { Text(it.exercise.name, style = MaterialTheme.typography.bodyMedium) }
                    if (exercises.size > 6) Text("y ${exercises.size - 6} más", style = MaterialTheme.typography.bodySmall)
                    if (exercises.isEmpty()) Text("Este día aún no tiene ejercicios", style = MaterialTheme.typography.bodyMedium)
                }
                HeroButton("Empezar") { nav.navigate(StartWorkoutRoute(suggestion.day.day.id)) }
                GhostButton("Otro entreno", { nav.navigate(StartWorkoutRoute()) }, Modifier.fillMaxWidth())
            }
            else -> {
                Text("Prepara tu rutina", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Crea una rutina o elige una plantilla y aquí verás qué toca cada día.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                HeroButton("Ver rutinas") {
                    nav.navigate(ProgramsRoute) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                GhostButton("Entreno libre", { nav.navigate(StartWorkoutRoute()) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun HeroButton(text: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().padding(top = 16.dp)) { Text(text) }
}

@Composable
private fun SummaryPanel(data: PeriodData, unit: WeightUnit) {
    val now = data.now
    val before = data.before
    Panel {
        Row(Modifier.fillMaxWidth()) {
            Compared("${now.workouts}", "Entrenos", before?.let { "${it.workouts}" }, Modifier.weight(1f))
            Compared("${now.sets}", "Series", before?.let { "${it.sets}" }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            Compared(Fmt.volume(now.volumeKg, unit), "Volumen", before?.let { Fmt.volume(it.volumeKg, unit) }, Modifier.weight(1f))
            Compared(Fmt.duration(now.durationSec), "Tiempo", before?.let { Fmt.duration(it.durationSec) }, Modifier.weight(1f))
        }
        if (before != null) Text(
            "Antes: el tramo anterior de la misma duración",
            Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Compared(value: String, label: String, before: String?, modifier: Modifier) {
    Column(modifier) {
        Stat(value, label)
        if (before != null) Text("Antes $before", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MusclePanel(sets: Map<Muscle, Double>) {
    val max = sets.values.maxOrNull()
    Panel {
        MuscleMap(sets.mapValues { (it.value / (max ?: 1.0)).toFloat() }, Modifier.padding(horizontal = 24.dp))
        if (max == null) Text(
            "Sin series en este periodo. Registra un entreno para ver qué músculos trabajas.",
            Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        ) else Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(Gutter)) {
            sets.entries.sortedByDescending { it.value }.take(3).forEach { (muscle, n) ->
                Stat(Fmt.num(n, 1), muscle.label, Modifier.weight(1f))
            }
        }
    }
}
