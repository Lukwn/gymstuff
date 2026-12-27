package dev.appgym.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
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
import dev.appgym.ui.workout.noPadding
import java.time.LocalDate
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

    Screen("Progreso") { padding ->
        val data = state ?: return@Screen Loading()
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (data.recent.isEmpty()) item {
                EmptyState(
                    Icons.Outlined.FitnessCenter, "Aún no hay entrenos",
                    "Termina tu primer entreno y aquí verás cómo avanzas.",
                )
            } else {
                item { SectionTitle("Últimos entrenos", action = "Ver todo") { nav.navigate(HistoryRoute) } }
                items(data.recent, key = { it.workout.id }) { WorkoutRow(nav, it, data.unit) }
                item { SectionTitle("Volumen por semana, ${data.unit.label}") }
                item {
                    Panel {
                        BarChart(data.weeks, "Volumen por semana", format = { "${Fmt.big(it)} ${data.unit.label}" })
                    }
                }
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
                        trailing = { TextButton({ muteStall(vm.app, s.exercise.id) }) { Text("Ignorar") } },
                        onClick = { nav.navigate(ExerciseStatsRoute(s.exercise.id)) },
                    )
                }
            }
            item { SectionTitle("Seguimiento") }
            item {
                Panel(padding = noPadding) {
                    val links = listOf(
                        Triple("Resumen semanal", Icons.Outlined.DateRange, WeeksRoute),
                        Triple("Salud", Icons.Outlined.MonitorHeart, HealthRoute),
                        Triple("Estadísticas", Icons.Outlined.BarChart, StatisticsRoute),
                        Triple("Historial", Icons.Outlined.FitnessCenter, HistoryRoute),
                        Triple("Medidas", Icons.Outlined.Straighten, MeasuresRoute),
                        Triple("Fotos", Icons.Outlined.PhotoLibrary, PhotosRoute()),
                        Triple("Objetivos", Icons.Outlined.Flag, GoalsRoute),
                        Triple("Notas", Icons.AutoMirrored.Outlined.StickyNote2, NotesRoute),
                    )
                    links.forEach { (title, icon, route) ->
                        ListRow(
                            title,
                            leading = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { nav.navigate(route) },
                        )
                    }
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
                                    style = MaterialTheme.typography.titleSmall,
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
