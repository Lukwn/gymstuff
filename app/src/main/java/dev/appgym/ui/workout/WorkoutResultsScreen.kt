package dev.appgym.ui.workout

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.WorkoutFull
import dev.appgym.data.repo.DriveError
import dev.appgym.data.repo.DriveState
import dev.appgym.data.repo.DriveStatus
import dev.appgym.data.repo.allSets
import dev.appgym.domain.Calc
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.Records
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.bySeries
import dev.appgym.domain.muscleSets
import dev.appgym.domain.seriesCount
import dev.appgym.domain.shouldWarnDrive
import dev.appgym.domain.workoutKey
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.EditableBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.components.state
import dev.appgym.ui.figure.MuscleBars
import dev.appgym.ui.figure.MuscleZone
import dev.appgym.ui.nav.DriveRoute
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
    val drive by vm.app.drive.state.collectAsStateWithLifecycle()
    val (data, unit, records) = state ?: return Screen("Resultados", onBack = { nav.popBackStack() }) { Loading() }
    val work = data.allSets.filter { it.effort != Effort.WARMUP.value }
    val volume = work.sumOf { Calc.volume(it.weightKg, it.reps) }
    val seconds = data.workout.durationSec ?: 0

    Screen(
        Fmt.day(data.workout.startedAt),
        onBack = { nav.popBackStack() },
        actions = {
            IconButton({ nav.navigate(WorkoutRoute(id)) { popUpTo<WorkoutResultsRoute> { inclusive = true } } }) { Icon(Icons.Outlined.Edit, "Editar entreno") }
            IconButton({ context.shareWorkout(data, unit) }) { Icon(Icons.Outlined.Share, "Compartir") }
        },
    ) { padding ->
        val uploaded = drive.connected && drive.workoutId == id
        val warn = uploaded && shouldWarnDrive(drive.missed) && drive.status != DriveStatus.DONE
        val openDrive = { nav.navigate(DriveRoute) }
        LazyColumn(contentPadding = padding) {
            if (warn) item { DriveWarning(drive, openDrive) }
            item {
                // Recién acabado, el titular lo celebra; en el historial, solo el nombre.
                val fresh = remember(id) { data.workout.finishedAt?.let { System.currentTimeMillis() - it < 10 * 60_000 } == true }
                BigTitle(
                    if (fresh) "${data.workout.name}, ${if (data.workout.name.startsWith("Sesión", true)) "hecha" else "hecho"}" else data.workout.name,
                    Modifier.padding(horizontal = Gutter).padding(top = 4.dp, bottom = 18.dp), maxHeight = 170.dp,
                )
            }
            val sets = muscleSets(data.exercises.flatMap { e -> e.sets.filter { it.effort != Effort.WARMUP.value }.bySeries().map { e.exercise.muscle to e.exercise.secondary } })
            if (sets.isNotEmpty()) item { MuscleZone(sets, Modifier.padding(bottom = 16.dp), height = 290.dp, both = true) }
            item {
                val stats = buildList {
                    add(Fmt.volume(volume, unit) to "Volumen")
                    add("${work.seriesCount()}" to "Series")
                    add(Fmt.duration(seconds) to "Tiempo")
                    add(Fmt.num(work.sumOf { it.reps ?: 0.0 }, 0) to "Repeticiones")
                    val distance = work.sumOf { it.distanceM ?: 0.0 }
                    if (distance > 0) add(Fmt.distance(distance) to "Distancia")
                    if (volume > 0 && seconds >= 60) add(Fmt.volume(volume / (seconds / 60.0), unit) to "Volumen por minuto")
                }
                Figures(stats)
            }
            if (uploaded && !warn && drive.status != DriveStatus.IDLE) item { DriveLine(drive, openDrive) }
            if (records.isNotEmpty()) {
                item { SectionTitle(if (records.size == 1) "1 récord nuevo" else "${records.size} récords nuevos") }
                item { RecordList(records) }
            }
            if (sets.isNotEmpty()) item {
                SectionTitle("Músculos")
                MuscleBars(sets)
            }
            item { SectionTitle("Ejercicios") }
            items(data.exercises.filter { it.sets.isNotEmpty() }, key = { it.entry.id }) { e ->
                ListRow(
                    e.exercise.name, detail = Fmt.sets(e.sets, unit),
                    // La última, sin filete si detrás viene la nota.
                    rule = data.workout.note.isBlank() || e.entry.id != data.exercises.lastOrNull { it.sets.isNotEmpty() }?.entry?.id,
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

/** Cifras en cuadrícula de dos, separadas por filetes. */
@Composable
private fun Figures(stats: List<Pair<String, String>>) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Column {
        stats.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().ruleBottom(line).height(IntrinsicSize.Min)) {
                pair.forEachIndexed { i, (value, label) ->
                    if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(line))
                    Column(Modifier.weight(1f).padding(horizontal = Gutter, vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                        val style = MaterialTheme.typography.displaySmall
                        Text(
                            value, style = style, maxLines = 1, softWrap = false,
                            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = style.fontSize),
                        )
                        Text(
                            label, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Los récords, en un bloque de acento. */
@Composable
private fun RecordList(records: List<NewRecord>) {
    val gym = MaterialTheme.gym
    Column(Modifier.fillMaxWidth().background(gym.obi)) {
        records.forEachIndexed { i, r ->
            Row(
                Modifier.fillMaxWidth()
                    .then(if (i == 0) Modifier else Modifier.ruleTop(gym.onObi.copy(alpha = 0.25f), Gutter))
                    .padding(horizontal = Gutter, vertical = 12.dp)
                    .semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.exercise, style = MaterialTheme.typography.titleMedium, color = gym.onObi)
                    Text("${r.what} · antes ${r.before}", style = MaterialTheme.typography.bodySmall, color = gym.onObi)
                }
                Text(r.value, style = MaterialTheme.typography.headlineMedium, color = gym.onObi)
            }
        }
    }
}

@Composable
private fun DriveWarning(drive: DriveState, onReview: () -> Unit) {
    Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.errorContainer) {
        Text("Llevas ${drive.missed} entrenos sin copia en Drive", style = MaterialTheme.typography.titleSmall)
        drive.error?.let { Text(it.message, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall) }
        TextButton(onReview, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
            Text("Revisar")
        }
    }
}

/** Cómo va la copia en Drive de este entreno. */
@Composable
private fun DriveLine(drive: DriveState, onFailed: () -> Unit) {
    val failed = drive.status == DriveStatus.FAILED
    val text = when (drive.status) {
        DriveStatus.UPLOADING -> "Subiendo copia a Drive"
        DriveStatus.DONE -> "Copia en Drive"
        DriveStatus.FAILED -> "No se pudo subir la copia a Drive"
        else ->
            if (drive.error == null || drive.error == DriveError.OFFLINE) "Copia en Drive pendiente de conexión"
            else "Copia en Drive pendiente: se reintentará sola"
    }
    val click = if (failed) Modifier.clickable(onClick = onFailed).heightIn(min = 48.dp) else Modifier
    Text(
        text,
        Modifier.fillMaxWidth().then(click).padding(horizontal = Gutter, vertical = 12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

internal fun Context.shareWorkout(data: WorkoutFull, unit: WeightUnit) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(data, unit))
    startActivity(Intent.createChooser(send, "Compartir entreno"))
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
