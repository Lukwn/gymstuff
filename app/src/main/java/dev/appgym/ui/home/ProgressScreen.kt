package dev.appgym.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.SetRow
import dev.appgym.domain.Bucket
import dev.appgym.domain.DateRange
import dev.appgym.domain.Fmt
import dev.appgym.domain.Metric
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.grouped
import dev.appgym.domain.weekStart
import dev.appgym.ui.components.Bar
import dev.appgym.ui.components.BarChart
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkAccent
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.GoalsRoute
import dev.appgym.ui.nav.HealthRoute
import dev.appgym.ui.nav.HistoryRoute
import dev.appgym.ui.nav.MeasuresRoute
import dev.appgym.ui.nav.NotesRoute
import dev.appgym.ui.nav.PhotosRoute
import dev.appgym.ui.nav.StatisticsRoute
import dev.appgym.ui.nav.WeeksRoute
import dev.appgym.ui.theme.gym
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

private const val WEEKS = 8L
private const val TOP = 10

private class TopExercise(val exercise: Exercise, val sessions: Int, val oneRepMax: Double?)

private class Stalled(val exercise: Exercise, val best: SetRow, val lastAt: Long)

private class ProgressData(
    val recent: List<WorkoutItem>,
    val weeks: List<Bar>,
    val top: List<TopExercise>,
    /** El entrenado más recientemente primero. */
    val stalled: List<Stalled>,
    val unit: WeightUnit,
)

private class ProgressVm(val app: App) : ViewModel() {
    val state = combine(
        app.db.workouts().headers(), app.db.workouts().setRows(), app.db.exercises().all(), app.settings.state,
    ) { headers, rows, exercises, settings ->
        val items = workoutItems(headers, rows)
        val today = LocalDate.now()
        val range = DateRange(weekStart(today, settings.firstDayOfWeek).minusWeeks(WEEKS - 1), today)
        val byId = exercises.associateBy { it.id }
        val trained = items.doneSessions.map { it.date }
        ProgressData(
            recent = items.filter { it.workout.status == WorkoutStatus.DONE }.take(3),
            weeks = grouped(items.doneSessions, range, Bucket.WEEK, settings.firstDayOfWeek).map { (start, t) ->
                val at = Fmt.startOfDay(start)
                Bar(Fmt.date(at, "d/M"), t.volumeKg * settings.weightUnit.perKg, "Semana del ${Fmt.date(at, "d MMM")}")
            },
            top = rows.groupBy { it.exerciseId }
                .map { (id, sets) -> Triple(id, sets.distinctBy { it.workoutId }.size, sets) }
                .sortedByDescending { it.second }
                .take(TOP)
                .mapNotNull { (id, sessions, sets) ->
                    byId[id]?.let { TopExercise(it, sessions, Metric.ONE_REP_MAX.ofSession(sets)) }
                },
            stalled = rows.groupBy { it.exerciseId }
                .mapNotNull { (id, sets) ->
                    val exercise = byId[id] ?: return@mapNotNull null
                    stallOf(exercise, sets, trained, today)?.let { Stalled(exercise, it.best, sets.last().startedAt) }
                }
                .sortedByDescending { it.lastAt },
            unit = settings.weightUnit,
        )
    }.flowOn(Dispatchers.Default).state(null)
}

@Composable
internal fun ProgressScreen(nav: NavController) {
    val vm = appViewModel { ProgressVm(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val workoutMenu = rememberWorkoutMenu(nav)

    Screen("Progreso") { padding ->
        val data = state ?: return@Screen Loading()
        LazyColumn(contentPadding = padding) {
            item {
                if (data.recent.isEmpty()) EmptyState(
                    Icons.Outlined.FitnessCenter, "Aún no hay entrenos",
                    "Termina tu primer entreno y aquí verás cómo avanzas.",
                ) else Volume(data.weeks, data.unit)
            }
            item {
                val links = listOf(
                    Triple("Resumen semanal", null, WeeksRoute),
                    Triple("Estadísticas", "Series, volumen y tiempo", StatisticsRoute),
                    Triple("Historial", null, HistoryRoute),
                    Triple("Medidas", "Peso y perímetros", MeasuresRoute),
                    Triple("Salud", null, HealthRoute),
                    Triple("Objetivos", null, GoalsRoute),
                    Triple("Fotos", null, PhotosRoute()),
                    Triple("Notas", null, NotesRoute),
                )
                Rule()
                links.forEach { (title, detail, route) ->
                    ListRow(
                        title, detail = detail,
                        trailing = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
                        onClick = { nav.navigate(route) },
                    )
                }
            }
            if (data.recent.isNotEmpty()) {
                item { SectionTitle("Últimos entrenos", action = "Ver todo") { nav.navigate(HistoryRoute) } }
                items(data.recent, key = { it.workout.id }) { WorkoutRow(nav, it, data.unit, workoutMenu) }
            }
            if (data.stalled.isNotEmpty()) {
                item { SectionTitle("Sin mejorar") }
                item {
                    Text(
                        "Tus 4 últimas sesiones no superan a las 4 anteriores.",
                        Modifier.padding(horizontal = Gutter), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(data.stalled, key = { "s${it.exercise.id}" }) { s ->
                    ListRow(
                        s.exercise.name,
                        detail = "Mejor serie: ${Fmt.set(s.best, data.unit)} · ${Fmt.day(s.best.startedAt)}",
                        leading = { ExerciseBadge(s.exercise) },
                        trailing = { InkAccent { TextButton({ muteStall(vm.app, s.exercise.id) }) { Text("Ignorar") } } },
                        onClick = { nav.navigate(ExerciseStatsRoute(s.exercise.id)) },
                    )
                }
            }
            if (data.top.isNotEmpty()) {
                item { SectionTitle("Ejercicios más entrenados") }
                items(data.top, key = { "e${it.exercise.id}" }) { t ->
                    ListRow(
                        t.exercise.name,
                        detail = if (t.sessions == 1) "1 sesión" else "${t.sessions} sesiones",
                        leading = { ExerciseBadge(t.exercise) },
                        trailing = t.oneRepMax?.let { best ->
                            {
                                Text(
                                    "1RM ${Fmt.num(best * data.unit.perKg, 1)} ${data.unit.label}",
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                            }
                        },
                        onClick = { nav.navigate(ExerciseStatsRoute(t.exercise.id)) },
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** El volumen de la semana elegida a lo grande y, debajo, las de las últimas semanas. */
@Composable
private fun Volume(weeks: List<Bar>, unit: WeightUnit) {
    var picked by remember(weeks) { mutableIntStateOf(weeks.lastIndex) }
    val week = weeks[picked]
    val previous = weeks.getOrNull(picked - 1)?.value?.takeIf { it > 0 }
    val change = previous?.let { ((week.value - it) / it * 100).roundToInt() }
    val whenText = if (picked == weeks.lastIndex) "esta semana" else "en la ${week.detail.replaceFirstChar { it.lowercase() }}"
    val changeText = when {
        // Una semana sin estrenar no es un 100 % menos.
        change == null || week.value == 0.0 && picked == weeks.lastIndex -> ""
        change > 0 -> ", un $change % más"
        change < 0 -> ", un ${-change} % menos"
        else -> ", igual que la anterior"
    }
    Column(Modifier.padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 12.dp)) {
        Text("VOLUMEN", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        BigNumber(Fmt.big(week.value), Modifier.padding(top = 14.dp, bottom = 10.dp), size = 112.dp)
        Text("${unit.label} $whenText$changeText", style = MaterialTheme.typography.titleSmall)
        BarChart(
            weeks, "Volumen por semana", Modifier.padding(top = 16.dp), height = 142.dp, color = MaterialTheme.gym.obi,
            format = { "${Fmt.big(it)} ${unit.label}" }, bare = true, onPick = { picked = it },
        )
    }
}
