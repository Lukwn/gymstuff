package dev.appgym.ui.workout

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.data.db.WorkoutFull
import dev.appgym.data.repo.allSets
import dev.appgym.domain.Calc
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.seriesCount
import dev.appgym.domain.workoutKey
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.DatePickerSheet
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.TimePickerSheet
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.nav.WorkoutExerciseRoute
import dev.appgym.ui.nav.WorkoutResultsRoute
import dev.appgym.ui.nav.WorkoutRoute
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

internal val noPadding = PaddingValues(0.dp)

private class WorkoutVm(val app: App, id: Long) : ViewModel() {
    val workout = app.db.workouts().observe(id).state(null)
}

/** Mantiene la pantalla encendida mientras se entrena, si así está en Ajustes. */
@Composable
internal fun KeepScreenOn(enabled: Boolean) {
    // El modificador lleva la cuenta: con el gesto atrás se componen y desechan otras pantallas que también lo piden.
    if (enabled) Spacer(Modifier.keepScreenOn())
}

@Composable
fun WorkoutScreen(nav: NavController, id: Long) {
    val vm = appViewModel { WorkoutVm(it, id) }
    val app = vm.app
    val full by vm.workout.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var dialog by remember { mutableStateOf<WorkoutDialog?>(null) }

    val data = full ?: return Screen("Entreno", onBack = { nav.popBackStack() }) { Loading() }
    val workout = data.workout
    val active = workout.status == WorkoutStatus.ACTIVE
    KeepScreenOn(active && settings.keepScreenOn)
    if (active) AskNotifications(app)

    fun again(status: WorkoutStatus, at: Long) {
        scope.launch { app.workouts.repeat(id, status, at)?.let { nav.navigate(WorkoutRoute(it)) } }
    }

    Screen(
        workout.name,
        onBack = { nav.popBackStack() },
        subtitle = Fmt.day(workout.startedAt) + " · " + Fmt.time(workout.startedAt),
        actions = {
            IconButton({ nav.navigate(ExercisePickerRoute(workoutId = id)) }) { Icon(Icons.Outlined.Add, "Añadir ejercicio") }
            OverflowMenu(buildList {
                add(MenuItem("Cambiar nombre", Icons.Outlined.Edit) { dialog = WorkoutDialog.Rename })
                add(MenuItem("Cambiar fecha", Icons.Outlined.Schedule) { dialog = WorkoutDialog.Date })
                add(MenuItem("Cambiar hora", Icons.Outlined.Schedule) { dialog = WorkoutDialog.Time })
                if (workout.status == WorkoutStatus.DONE) {
                    add(MenuItem("Repetir ahora", Icons.Outlined.EventRepeat) {
                        scope.launch {
                            val running = app.db.workouts().activeId()
                            if (running != null) nav.navigate(WorkoutRoute(running))
                            else again(WorkoutStatus.ACTIVE, System.currentTimeMillis())
                        }
                    })
                    add(MenuItem("Reabrir", Icons.Outlined.LockOpen) { scope.launch { app.workouts.reopen(workout) } })
                }
                add(MenuItem("Eliminar entreno", Icons.Outlined.Delete, danger = true) { dialog = WorkoutDialog.Delete })
            })
        },
        bottomBar = {
            Button(
                onClick = {
                    when (workout.status) {
                        WorkoutStatus.ACTIVE -> dialog = WorkoutDialog.Finish
                        WorkoutStatus.DONE -> nav.navigate(WorkoutResultsRoute(id))
                        WorkoutStatus.PLANNED -> scope.launch {
                            val running = app.db.workouts().activeId()
                            if (running != null) nav.navigate(WorkoutRoute(running)) else app.workouts.startPlanned(workout)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
            ) {
                Text(
                    when (workout.status) {
                        WorkoutStatus.ACTIVE -> "Terminar entreno"
                        WorkoutStatus.DONE -> "Ver resultados"
                        WorkoutStatus.PLANNED -> "Empezar entreno"
                    }
                )
            }
        },
    ) { padding ->
        var items by remember { mutableStateOf(data.exercises) }
        LaunchedEffect(data) { items = data.exercises }
        val listState = rememberLazyListState()
        val reorder = rememberReorderableLazyListState(listState) { from, to ->
            val a = items.indexOfFirst { it.entry.id == from.key }
            val b = items.indexOfFirst { it.entry.id == to.key }
            if (a >= 0 && b >= 0) items = items.toMutableList().apply { add(b, removeAt(a)) }
        }
        LazyColumn(state = listState, contentPadding = padding) {
            item { Summary(data, settings.weightUnit.label) { kg -> Fmt.big(kg * settings.weightUnit.perKg) } }
            if (items.isEmpty()) item {
                EmptyState(
                    Icons.Outlined.FitnessCenter, "Aún no hay ejercicios",
                    "Añade el primero y empieza a registrar series.",
                    action = "Añadir ejercicio", onAction = { nav.navigate(ExercisePickerRoute(workoutId = id)) },
                )
            } else item { SectionTitle("Ejercicios") }
            items(items, key = { it.entry.id }) { row ->
                ReorderableItem(reorder, key = row.entry.id) { dragging ->
                    Surface(
                        color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        ExerciseRow(
                            row,
                            summary = Fmt.sets(row.sets, settings.weightUnit),
                            handle = {
                                IconButton(
                                    {},
                                    Modifier.draggableHandle(onDragStopped = {
                                        val ordered = items.mapIndexed { i, e -> e.entry.copy(position = i) }
                                        app.scope.launch { app.db.workouts().updateExercises(ordered) }
                                    }),
                                ) { Icon(Icons.Outlined.DragHandle, "Mover ${row.exercise.name}", tint = MaterialTheme.colorScheme.outline) }
                            },
                            onClick = { nav.navigate(WorkoutExerciseRoute(id, row.entry.id)) },
                        )
                    }
                }
            }
            item {
                var note by remember(workout.id) { mutableStateOf(workout.note) }
                SectionTitle("Nota")
                NoteField(
                    note,
                    { note = it; app.scope.launch { app.db.workouts().get(id)?.let { w -> app.db.workouts().update(w.workout.copy(note = note)) } } },
                    "Sensaciones, sueño, molestias",
                    Modifier.padding(horizontal = Gutter).padding(bottom = 16.dp),
                )
            }
        }
    }

    val close = { dialog = null }
    when (dialog) {
        null -> Unit
        WorkoutDialog.Delete -> ConfirmDialog("Eliminar entreno", "Se borrarán también sus series. No se puede deshacer.", "Eliminar", close) {
            if (active) app.restTimer.stop()
            app.scope.launch { app.db.workouts().delete(workout) }
            nav.popBackStack()
        }
        WorkoutDialog.Rename -> RenameDialog(workout.name, close) { app.scope.launch { app.db.workouts().update(workout.copy(name = it)) } }
        WorkoutDialog.Date -> DatePickerSheet(workout.startedAt, close) { app.scope.launch { app.db.workouts().update(workout.movedTo(it)) } }
        WorkoutDialog.Time -> TimePickerSheet(workout.startedAt, close) { app.scope.launch { app.db.workouts().update(workout.movedTo(it)) } }
        WorkoutDialog.Finish -> FinishDialog(data, close) { at ->
            app.restTimer.stop()
            app.scope.launch {
                app.workouts.finish(workout, at)
                app.drive.workoutFinished(id)
                app.backup.auto()
            }
            nav.navigate(WorkoutResultsRoute(id)) { popUpTo<WorkoutRoute> { inclusive = true } }
        }
    }
}

private enum class WorkoutDialog { Delete, Rename, Date, Time, Finish }

/** Cambia el inicio sin alterar la duración. */
private fun Workout.movedTo(start: Long) = copy(startedAt = start, finishedAt = finishedAt?.let { it + (start - startedAt) })

@Composable
private fun AskNotifications(app: App) {
    if (Build.VERSION.SDK_INT < 33) return
    // El entreno ya ha empezado cuando se pide: hay que publicar su notificación al concederlo.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) app.scope.launch { app.notifier.update() }
    }
    val owner = LocalLifecycleOwner.current
    // Asomar por detrás durante el gesto atrás no debe abrir el diálogo del permiso.
    LaunchedEffect(Unit) { owner.lifecycle.withResumed { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) } }
}

@Composable
private fun Summary(data: WorkoutFull, unit: String, volume: (Double) -> String) {
    val sets = data.allSets
    Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        when (data.workout.status) {
            WorkoutStatus.ACTIVE -> {
                val now by rememberNow(1000)
                Stat(Fmt.clock((now - data.workout.startedAt) / 1000), "Tiempo", color = MaterialTheme.colorScheme.primary)
            }
            WorkoutStatus.DONE -> Stat(Fmt.duration(data.workout.durationSec ?: 0), "Duración")
            WorkoutStatus.PLANNED -> Stat(data.exercises.size.toString(), "Ejercicios")
        }
        if (data.workout.status != WorkoutStatus.PLANNED) {
            Stat(sets.seriesCount().toString(), "Series")
            Stat(volume(sets.filter { it.effort != Effort.WARMUP.value }.sumOf { Calc.volume(it.weightKg, it.reps) }), "Volumen, $unit")
        }
    }
}

@Composable
private fun ExerciseRow(row: WorkoutExerciseFull, summary: String, handle: @Composable () -> Unit, onClick: () -> Unit) {
    val planned = Calc.targetSets(row.entry.target)
    val work = row.sets.seriesCount()
    val done = row.entry.finishedAt != null || (planned != null && work >= planned)
    ListRow(
        row.exercise.name,
        detail = summary.ifEmpty { row.entry.target.ifEmpty { "Sin series" } },
        leading = {
            Box {
                val heaviest = remember(row.sets) { row.sets.mapNotNull { it.weightKg }.maxOrNull() }
                ExerciseBadge(row.exercise, entry = workoutKey(row.entry.id), weightKg = heaviest)
                if (row.entry.superset != null) Box(
                    Modifier.align(Alignment.CenterStart).size(width = 4.dp, height = 48.dp).background(MaterialTheme.colorScheme.tertiary)
                )
            }
        },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                if (done) Icon(Icons.Outlined.CheckCircle, "Hecho", tint = MaterialTheme.colorScheme.tertiary)
                else if (planned != null) Tag("$work/$planned")
                else if (row.sets.isNotEmpty()) Tag("$work")
            }
            handle()
        },
        onClick = onClick,
    )
}

@Composable
private fun RenameDialog(name: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nombre del entreno") },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = { TextButton({ onSave(text.trim()); onDismiss() }, enabled = text.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

/** Si la última serie fue hace rato, ofrece esa hora como final. */
@Composable
private fun FinishDialog(data: WorkoutFull, onDismiss: () -> Unit, onFinish: (Long) -> Unit) {
    val now = remember { System.currentTimeMillis() }
    val last = data.allSets.maxOfOrNull { it.completedAt }
    val stale = last != null && now - last > 15 * 60_000
    val pending = data.exercises.count { it.sets.isEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Terminar entreno") },
        text = {
            Text(
                buildString {
                    append(
                        when (pending) {
                            0 -> "Has registrado todos los ejercicios."
                            1 -> "Queda 1 ejercicio sin series."
                            else -> "Quedan $pending ejercicios sin series."
                        }
                    )
                    if (stale) append(" La última serie fue a las ${Fmt.time(last)}.")
                }
            )
        },
        confirmButton = { TextButton({ onDismiss(); onFinish(if (stale) last else now) }) { Text(if (stale) "Terminar a las ${Fmt.time(last)}" else "Terminar") } },
        dismissButton = {
            if (stale) TextButton({ onDismiss(); onFinish(now) }) { Text("Terminar ahora") }
            else TextButton(onDismiss) { Text("Seguir") }
        },
    )
}
