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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.ContextMenu
import dev.appgym.ui.components.DatePickerSheet
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Segments
import dev.appgym.ui.components.TimePickerSheet
import dev.appgym.ui.components.appFieldColors
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.menuClickable
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.WorkoutExerciseRoute
import dev.appgym.ui.nav.WorkoutResultsRoute
import dev.appgym.ui.nav.WorkoutRoute
import dev.appgym.ui.programs.RestsDialog
import dev.appgym.ui.theme.gym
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
    var resting by remember { mutableStateOf<Long?>(null) }
    var removing by remember { mutableStateOf<Long?>(null) }

    val data = full ?: return Screen("Entreno", onBack = { nav.popBackStack() }) { Loading() }
    val workout = data.workout
    val active = workout.status == WorkoutStatus.ACTIVE
    KeepScreenOn(active && settings.keepScreenOn)
    if (active) AskNotifications(app)

    val topTitle = when (workout.status) {
        WorkoutStatus.ACTIVE -> {
            val now by rememberNow(1000)
            Fmt.clock(((now - workout.startedAt) / 1000).coerceAtLeast(0))
        }
        WorkoutStatus.DONE -> Fmt.day(workout.startedAt)
        WorkoutStatus.PLANNED -> Fmt.day(workout.startedAt)
    }
    val topSubtitle = when (workout.status) {
        WorkoutStatus.ACTIVE -> null
        WorkoutStatus.DONE -> workout.durationSec?.let { Fmt.duration(it) } ?: Fmt.time(workout.startedAt)
        WorkoutStatus.PLANNED -> Fmt.time(workout.startedAt)
    }

    Screen(
        topTitle,
        onBack = { nav.popBackStack() },
        subtitle = topSubtitle,
        actions = {
            OverflowMenu(buildList {
                add(MenuItem("Añadir ejercicio", Icons.Outlined.Add) { nav.navigate(ExercisePickerRoute(workoutId = id)) })
                add(MenuItem("Cambiar nombre", Icons.Outlined.Edit) { dialog = WorkoutDialog.Rename })
                add(MenuItem("Cambiar fecha", Icons.Outlined.Schedule) { dialog = WorkoutDialog.Date })
                add(MenuItem("Cambiar hora", Icons.Outlined.Schedule) { dialog = WorkoutDialog.Time })
                if (workout.status == WorkoutStatus.DONE) {
                    add(MenuItem("Repetir ahora", Icons.Outlined.EventRepeat) {
                        scope.launch { app.repeatNow(id)?.let { nav.navigate(WorkoutRoute(it)) } }
                    })
                    add(MenuItem("Reabrir", Icons.Outlined.LockOpen) { scope.launch { app.workouts.reopen(workout) } })
                }
                add(MenuItem("Eliminar entreno", Icons.Outlined.Delete, danger = true) { dialog = WorkoutDialog.Delete })
            })
        },
        bottomBar = {
            val label = when (workout.status) {
                WorkoutStatus.ACTIVE -> "Terminar"
                WorkoutStatus.DONE -> "Ver resultados"
                WorkoutStatus.PLANNED -> "Empezar"
            }
            val onClick: () -> Unit = {
                when (workout.status) {
                    WorkoutStatus.ACTIVE -> dialog = WorkoutDialog.Finish
                    WorkoutStatus.DONE -> nav.navigate(WorkoutResultsRoute(id))
                    WorkoutStatus.PLANNED -> scope.launch { app.startUnlessRunning(workout)?.let { nav.navigate(WorkoutRoute(it)) } }
                }
            }
            Box(
                Modifier.fillMaxWidth().ruleTop(MaterialTheme.colorScheme.outlineVariant)
                    .navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
            ) {
                InkButton(label, onClick, Modifier.fillMaxWidth())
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
        // Una sola zona de acento: señala el ejercicio que toca ahora.
        val currentId = if (active) items.firstOrNull { !it.isDone }?.entry?.id else null
        fun exerciseMenu(row: WorkoutExerciseFull) = buildList {
            val index = items.indexOfFirst { it.entry.id == row.entry.id }
            add(MenuItem("Resultados anteriores", Icons.Outlined.Insights) { nav.navigate(ExerciseStatsRoute(row.exercise.id)) })
            add(MenuItem("Técnica", Icons.Outlined.Info) { nav.navigate(ExerciseRoute(row.exercise.id)) })
            add(MenuItem("Descansos", Icons.Outlined.Timer) { resting = row.entry.id })
            if (index >= 0 && canLinkNext(items, index)) add(MenuItem("Superserie con el siguiente", Icons.Outlined.Link) {
                app.scope.launch { app.db.workouts().updateExercises(linkNext(items, index)) }
            })
            if (index >= 0 && groupOf(items, index).size > 1) add(MenuItem("Deshacer superserie", Icons.Outlined.LinkOff) {
                app.scope.launch { app.db.workouts().updateExercises(unlinkGroup(items, index)) }
            })
            add(MenuItem("Quitar del entreno", Icons.Outlined.Delete, danger = true) { removing = row.entry.id })
        }
        LazyColumn(state = listState, contentPadding = padding) {
            item { Header(data, settings.weightUnit) }
            if (items.isEmpty()) item {
                EmptyState(
                    Icons.Outlined.FitnessCenter, "Aún no hay ejercicios",
                    "Añade el primero y empieza a registrar series.",
                    action = "Añadir ejercicio", onAction = { nav.navigate(ExercisePickerRoute(workoutId = id)) },
                )
            }
            items(items, key = { it.entry.id }) { row ->
                val current = row.entry.id == currentId
                ReorderableItem(reorder, key = row.entry.id) { dragging ->
                    val onObi = current && !dragging
                    val gym = MaterialTheme.gym
                    val colors = MaterialTheme.colorScheme
                    Surface(
                        color = when {
                            dragging -> colors.surfaceContainerHigh
                            current -> gym.obi
                            else -> colors.background
                        },
                        shape = RectangleShape,
                    ) {
                        ExerciseRow(
                            row,
                            current = onObi,
                            summary = Fmt.sets(row.sets, settings.weightUnit),
                            handle = {
                                IconButton(
                                    {},
                                    Modifier.draggableHandle(onDragStopped = {
                                        val ordered = items.mapIndexed { i, e -> e.entry.copy(position = i) }
                                        app.scope.launch { app.db.workouts().updateExercises(ordered) }
                                    }),
                                ) {
                                    Icon(
                                        Icons.Outlined.DragHandle,
                                        "Mover ${row.exercise.name}",
                                        tint = if (onObi) gym.onObi.copy(alpha = 0.6f) else colors.outline,
                                    )
                                }
                            },
                            menu = { exerciseMenu(row) },
                            onClick = { nav.navigate(WorkoutExerciseRoute(id, row.entry.id)) },
                        )
                    }
                }
            }
            if (items.isNotEmpty()) item {
                ListRow(
                    "Añadir ejercicio",
                    trailing = { Icon(Icons.Outlined.Add, null) },
                    onClick = { nav.navigate(ExercisePickerRoute(workoutId = id)) },
                )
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
    when (val open = dialog) {
        null -> Unit
        WorkoutDialog.Finish -> FinishDialog(data, close) { at ->
            app.restTimer.stop()
            app.scope.launch {
                app.workouts.finish(workout, at)
                app.drive.workoutFinished(id)
                app.backup.auto()
            }
            nav.navigate(WorkoutResultsRoute(id)) { popUpTo<WorkoutRoute> { inclusive = true } }
        }
        else -> WorkoutEditDialog(app, open, workout, close) { nav.popBackStack() }
    }
    data.exercises.find { it.entry.id == resting }?.let { row ->
        RestsDialog(app, row.entry.rests, row.exercise, settings, { resting = null }) {
            val updated = row.entry.copy(rests = it)
            app.scope.launch { app.db.workouts().updateExercise(updated) }
        }
    }
    data.exercises.find { it.entry.id == removing }?.let { RemoveEntryDialog(app, it) { removing = null } }
}

internal enum class WorkoutDialog { Delete, Rename, Date, Time, Finish }

/** Eliminar, nombre, fecha y hora de un entreno. [WorkoutDialog.Finish] es solo de su pantalla. */
@Composable
internal fun WorkoutEditDialog(app: App, dialog: WorkoutDialog, workout: Workout, onDismiss: () -> Unit, onDeleted: () -> Unit = {}) {
    // Se relee antes de guardar para no pisar lo que haya cambiado mientras tanto.
    fun update(change: (Workout) -> Workout) {
        app.scope.launch { app.db.workouts().get(workout.id)?.let { app.db.workouts().update(change(it.workout)) } }
    }
    when (dialog) {
        WorkoutDialog.Delete -> ConfirmDialog("Eliminar entreno", "Se borrarán también sus series. No se puede deshacer.", "Eliminar", onDismiss) {
            if (workout.status == WorkoutStatus.ACTIVE) app.restTimer.stop()
            app.scope.launch { app.db.workouts().delete(workout) }
            onDeleted()
        }
        WorkoutDialog.Rename -> RenameDialog(workout.name, onDismiss) { name -> update { it.copy(name = name) } }
        WorkoutDialog.Date -> DatePickerSheet(workout.startedAt, onDismiss) { at -> update { it.movedTo(at) } }
        WorkoutDialog.Time -> TimePickerSheet(workout.startedAt, onDismiss) { at -> update { it.movedTo(at) } }
        WorkoutDialog.Finish -> Unit
    }
}

/** El entreno al que ir al repetir [id]: el que ya está en curso o, si no, su copia. */
internal suspend fun App.repeatNow(id: Long): Long? =
    db.workouts().activeId() ?: workouts.repeat(id, WorkoutStatus.ACTIVE, System.currentTimeMillis())

/** Empieza el entreno planificado. Con otro en curso no lo hace y devuelve el id de ese. */
internal suspend fun App.startUnlessRunning(workout: Workout): Long? {
    val running = db.workouts().activeId()
    if (running == null) workouts.startPlanned(workout)
    return running
}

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

/** Titular del entreno, casillas de avance, series y volumen. */
@Composable
private fun Header(data: WorkoutFull, unit: dev.appgym.domain.WeightUnit) {
    val workSets = data.exercises.sumOf { it.sets.seriesCount() }
    val plannedSets = data.exercises.sumOf { maxOf(Calc.targetSets(it.entry.target) ?: 0, it.sets.seriesCount()) }
    val volumeKg = data.allSets.filter { it.effort != Effort.WARMUP.value }.sumOf { Calc.volume(it.weightKg, it.reps) }
    Column(Modifier.fillMaxWidth()) {
        BigTitle(
            data.workout.name,
            Modifier.padding(horizontal = Gutter).padding(top = 4.dp, bottom = 16.dp),
            maxHeight = 110.dp,
        )
        if (plannedSets > 0 && data.workout.status != WorkoutStatus.PLANNED) {
            Segments(workSets, plannedSets, Modifier.padding(horizontal = Gutter).padding(bottom = 12.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val left = when (data.workout.status) {
                WorkoutStatus.PLANNED -> if (data.exercises.size == 1) "1 ejercicio" else "${data.exercises.size} ejercicios"
                else -> when {
                    plannedSets > 0 -> "$workSets de $plannedSets series"
                    workSets == 1 -> "1 serie"
                    else -> "$workSets series"
                }
            }
            Text(left, style = MaterialTheme.typography.titleSmall)
            if (data.workout.status != WorkoutStatus.PLANNED) {
                Text(Fmt.volume(volumeKg, unit), style = MaterialTheme.typography.titleSmall)
            }
        }
        Rule()
    }
}

private val WorkoutExerciseFull.isDone: Boolean
    get() = entry.finishedAt != null || Calc.targetSets(entry.target)?.let { sets.seriesCount() >= it } == true

@Composable
private fun ExerciseRow(
    row: WorkoutExerciseFull, current: Boolean, summary: String, handle: @Composable () -> Unit,
    menu: () -> List<MenuItem>, onClick: () -> Unit,
) {
    val planned = Calc.targetSets(row.entry.target)
    val work = row.sets.seriesCount()
    val done = row.isDone
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val ink = if (current) gym.onObi else colors.onSurface
    val badgeSize = if (current) 64.dp else 52.dp
    val count = when {
        planned != null -> "$work/$planned"
        done || row.sets.isNotEmpty() -> "$work"
        else -> null
    }
    CompositionLocalProvider(LocalContentColor provides ink) {
        ContextMenu(menu) { onLongClick ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .menuClickable(onLongClick, onClick = onClick)
                    .then(if (current) Modifier else Modifier.ruleBottom(colors.outlineVariant, Gutter))
                    .heightIn(min = if (current) 96.dp else 70.dp)
                    .padding(start = Gutter, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box {
                    val heaviest = remember(row.sets) { row.sets.mapNotNull { it.weightKg }.maxOrNull() }
                    ExerciseBadge(
                        row.exercise, entry = workoutKey(row.entry.id), size = badgeSize, weightKg = heaviest, onObi = current,
                    )
                    if (row.entry.superset != null) Box(
                        Modifier.align(Alignment.CenterStart).size(width = 4.dp, height = badgeSize)
                            .background(if (current) gym.onObi else colors.onSurfaceVariant)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(row.exercise.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val detail = summary.ifEmpty { row.entry.target.ifEmpty { "Sin series" } }
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (current) gym.onObi else colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (count != null) Text(
                    count,
                    Modifier
                        .alpha(if (done && !current) 0.55f else 1f)
                        .semantics { if (done) contentDescription = "Hecho, $count" },
                    style = if (current) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                )
                handle()
            }
        }
    }
}

@Composable
private fun RenameDialog(name: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = "Nombre del entreno",
        text = { OutlinedTextField(text, { text = it }, singleLine = true, colors = appFieldColors()) },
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
    AppDialog(
        onDismissRequest = onDismiss,
        title = "Terminar entreno",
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
