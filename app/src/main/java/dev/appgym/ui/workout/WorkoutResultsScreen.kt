package dev.appgym.ui.workout

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.WorkoutFull
import dev.appgym.data.repo.allSets
import dev.appgym.domain.Calc
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.Records
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.bySeries
import dev.appgym.domain.muscleLoad
import dev.appgym.domain.seriesCount
import dev.appgym.domain.workoutKey
import dev.appgym.ui.components.EditableBadge
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MuscleMap
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.nav.WorkoutResultsRoute
import dev.appgym.ui.nav.WorkoutRoute
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.flow.combine

internal data class NewRecord(val exercise: String, val what: String, val value: String, val before: String)

private class ResultsVm(val app: App, id: Long) : ViewModel() {
    val state = combine(app.db.workouts().observe(id), app.db.workouts().setRows(), app.settings.state) { full, rows, settings ->
        full?.let { w ->
            val old = rows.filter { it.startedAt < w.workout.startedAt && it.workoutId != id }.groupBy { it.exerciseId }
            Triple(w, settings.weightUnit, w.exercises.flatMap { e -> newRecords(e.exercise.name, Records.of(old[e.exercise.id].orEmpty()), Records.of(e.sets), settings.weightUnit) })
        }
    }.state(null)
}

/** Solo cuenta como récord si había una marca anterior que superar. */
internal fun newRecords(name: String, old: Records, new: Records, unit: WeightUnit): List<NewRecord> = buildList {
    fun check(what: String, a: Double?, b: Double?, show: (Double) -> String) {
        if (a != null && b != null && b > a + 1e-6) add(NewRecord(name, what, show(b), show(a)))
    }
    check("Peso máximo", old.maxWeight, new.maxWeight) { Fmt.weight(it, unit) }
    check("1RM estimado", old.oneRepMax, new.oneRepMax) { Fmt.num(it * unit.perKg, 1) + " " + unit.label }
    check("Repeticiones", old.maxReps, new.maxReps) { Fmt.num(it) }
    check("Tiempo", old.maxTimeSec?.toDouble(), new.maxTimeSec?.toDouble()) { Fmt.clock(it.toLong()) }
    check("Distancia", old.maxDistanceM, new.maxDistanceM) { Fmt.distance(it) }
}

@Composable
fun WorkoutResultsScreen(nav: NavController, id: Long) {
    val vm = appViewModel { ResultsVm(it, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val (data, unit, records) = state ?: return Screen("Resultados", onBack = { nav.popBackStack() }) { Loading() }
    val work = data.allSets.filter { it.effort != Effort.WARMUP.value }
    val volume = work.sumOf { Calc.volume(it.weightKg, it.reps) }
    val seconds = data.workout.durationSec ?: 0

    Screen(
        data.workout.name,
        onBack = { nav.popBackStack() },
        subtitle = Fmt.day(data.workout.startedAt),
        actions = {
            IconButton({ nav.navigate(WorkoutRoute(id)) { popUpTo<WorkoutResultsRoute> { inclusive = true } } }) { Icon(Icons.Outlined.Edit, "Editar entreno") }
            IconButton({
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(data, unit))
                context.startActivity(Intent.createChooser(send, "Compartir entreno"))
            }) { Icon(Icons.Outlined.Share, "Compartir") }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Panel {
                    val stats = buildList {
                        add(Fmt.duration(seconds) to "Duración")
                        add(Fmt.volume(volume, unit) to "Volumen")
                        add("${work.seriesCount()}" to "Series")
                        add(Fmt.num(work.sumOf { it.reps ?: 0.0 }, 0) to "Repeticiones")
                        val distance = work.sumOf { it.distanceM ?: 0.0 }
                        if (distance > 0) add(Fmt.distance(distance) to "Distancia")
                        if (volume > 0 && seconds >= 60) add(Fmt.volume(volume / (seconds / 60.0), unit) to "Volumen por minuto")
                    }
                    stats.chunked(2).forEachIndexed { i, pair ->
                        if (i > 0) Spacer(Modifier.height(16.dp))
                        Row(Modifier.fillMaxWidth()) {
                            pair.forEach { (v, l) -> Stat(v, l, Modifier.weight(1f)) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (records.isNotEmpty()) {
                item { SectionTitle(if (records.size == 1) "1 récord nuevo" else "${records.size} récords nuevos") }
                item {
                    Panel(padding = noPadding) {
                        records.forEach { r ->
                            ListRow(
                                r.exercise, detail = "${r.what} · antes ${r.before}",
                                leading = { Icon(Icons.Outlined.EmojiEvents, null, tint = MaterialTheme.gym.record) },
                                trailing = { Text(r.value, style = MaterialTheme.typography.headlineSmall) },
                            )
                        }
                    }
                }
            }
            val load = muscleLoad(data.exercises.flatMap { e -> e.sets.filter { it.effort != Effort.WARMUP.value }.bySeries().map { e.exercise.muscle to e.exercise.secondary } })
            if (load.isNotEmpty()) item {
                SectionTitle("Músculos trabajados")
                Panel { MuscleMap(load, Modifier.padding(horizontal = 24.dp)) }
            }
            item { SectionTitle("Ejercicios") }
            items(data.exercises.filter { it.sets.isNotEmpty() }, key = { it.entry.id }) { e ->
                ListRow(
                    e.exercise.name, detail = Fmt.sets(e.sets, unit),
                    leading = {
                        val key = workoutKey(e.entry.id)
                        val heaviest = remember(e.sets) { e.sets.mapNotNull { it.weightKg }.maxOrNull() }
                        EditableBadge(e.exercise, key, { nav.navigate(IllustrationRoute(e.exercise.id, key)) }, weightKg = heaviest)
                    },
                    onClick = { nav.navigate(ExerciseStatsRoute(e.exercise.id)) },
                )
            }
            if (data.workout.note.isNotBlank()) item {
                SectionTitle("Nota")
                Panel { Text(data.workout.note) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

internal fun shareText(data: WorkoutFull, unit: WeightUnit): String = buildString {
    appendLine("${data.workout.name} · ${Fmt.day(data.workout.startedAt)}")
    data.workout.durationSec?.let { appendLine(Fmt.duration(it)) }
    data.exercises.filter { it.sets.isNotEmpty() }.forEach { e ->
        appendLine()
        appendLine(e.exercise.name)
        e.sets.bySeries().forEachIndexed { i, s -> appendLine("${i + 1}. ${Fmt.group(s, unit)}") }
    }
}.trim()
