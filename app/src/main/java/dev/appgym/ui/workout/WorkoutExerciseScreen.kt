package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Tracks
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.data.db.WorkoutSet
import dev.appgym.data.repo.AppSettings
import dev.appgym.data.repo.joinWithPrevious
import dev.appgym.data.repo.splitGroup
import dev.appgym.domain.Calc
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.Records
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.continuesGroup
import dev.appgym.domain.isWork
import dev.appgym.domain.matchSets
import dev.appgym.domain.seriesCount
import dev.appgym.domain.workoutKey
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EditableBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.NumberStepper
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.RestPickerDialog
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.photo
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.nav.WorkoutExerciseRoute
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private class EntriesVm(val app: App, workoutId: Long) : ViewModel() {
    val workout = app.db.workouts().observe(workoutId).state(null)
}

/** Ejercicio en curso. Deslizar a los lados cambia de ejercicio. */
@Composable
fun WorkoutExerciseScreen(nav: NavController, route: WorkoutExerciseRoute) {
    val vm = appViewModel { EntriesVm(it, route.workoutId) }
    val app = vm.app
    val full by vm.workout.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val data = full ?: return Screen("Ejercicio", onBack = { nav.popBackStack() }) { Loading() }
    val entries = data.exercises
    if (entries.isEmpty()) {
        LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }
    KeepScreenOn(data.workout.status == WorkoutStatus.ACTIVE && settings.keepScreenOn)

    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(entries.indexOfFirst { it.entry.id == route.entryId }.coerceAtLeast(0)) { entries.size }
    val index = pager.currentPage.coerceIn(entries.indices)
    val current = entries[index]
    LaunchedEffect(current.entry.id, data.workout.status) {
        if (data.workout.status == WorkoutStatus.ACTIVE) app.notifier.view(current.entry.id)
    }
    val group = groupOf(entries, index)
    var dialog by remember { mutableStateOf<EntryDialog?>(null) }

    fun save(entry: WorkoutExercise) = app.scope.launch { app.db.workouts().updateExercise(entry) }
    fun chooseIllustration(row: WorkoutExerciseFull) = nav.navigate(IllustrationRoute(row.exercise.id, workoutKey(row.entry.id)))
    fun goTo(i: Int) = scope.launch { pager.animateScrollToPage(i) }

    fun rest(seconds: Int?, fallback: Int, next: WorkoutExerciseFull) {
        if (settings.restAuto && data.workout.status == WorkoutStatus.ACTIVE) app.restTimer.start(seconds ?: fallback, next.exercise.name)
    }

    /** Descanso y salto tras guardar una serie. En superserie solo se descansa al cerrar la ronda. */
    fun afterSet(effort: Int?) {
        val rests = current.entry.rests
        val place = group.indexOf(index)
        val roundOpen = group.size > 1 && place < group.lastIndex
        val next = if (group.size > 1 && settings.autoNextInSuperset) group[(place + 1) % group.size] else index
        when {
            roundOpen -> app.restTimer.stop()
            effort == Effort.WARMUP.value -> rest(rests.warmup, settings.restWarmupSec, entries[next])
            else -> rest(rests.work, settings.restWorkSec, entries[next])
        }
        if (next != index) goTo(next)
    }

    fun finishExercise() {
        save(current.entry.copy(finishedAt = System.currentTimeMillis()))
        val next = (index + 1..entries.lastIndex).firstOrNull { entries[it].entry.finishedAt == null }
        if (next == null) {
            app.restTimer.stop()
            nav.popBackStack()
        } else {
            rest(current.entry.rests.afterExercise, settings.restAfterExerciseSec, entries[next])
            if (settings.autoNextExercise) goTo(next)
        }
    }

    Screen(
        current.exercise.name,
        onBack = { nav.popBackStack() },
        subtitle = "${index + 1} de ${entries.size}" + (if (group.size > 1) " · Superserie" else "") +
            current.entry.target.let { if (it.isBlank()) "" else " · Objetivo $it" },
        actions = {
            IconButton({ nav.navigate(ExerciseStatsRoute(current.exercise.id)) }) { Icon(Icons.Outlined.Insights, "Resultados anteriores") }
            OverflowMenu(buildList {
                add(MenuItem("Técnica", Icons.Outlined.Info) { nav.navigate(ExerciseRoute(current.exercise.id)) })
                add(MenuItem("Ilustración", Icons.Outlined.Image) { chooseIllustration(current) })
                add(MenuItem("Descanso entre series", Icons.Outlined.Timer) { dialog = EntryDialog.RestWork })
                add(MenuItem("Descanso de calentamiento", Icons.Outlined.Timer) { dialog = EntryDialog.RestWarmup })
                add(MenuItem("Descanso al terminar", Icons.Outlined.Timer) { dialog = EntryDialog.RestAfter })
                add(MenuItem("Qué se mide", Icons.Outlined.Straighten) { dialog = EntryDialog.Tracks })
                if (index < entries.lastIndex && index + 1 !in group) add(MenuItem("Superserie con el siguiente", Icons.Outlined.Link) {
                    val next = entries[index + 1].entry
                    val number = current.entry.superset ?: next.superset ?: ((entries.maxOfOrNull { it.entry.superset ?: 0 } ?: 0) + 1)
                    val members = (group + groupOf(entries, index + 1)).distinct().map { entries[it].entry.copy(superset = number) }
                    app.scope.launch { app.db.workouts().updateExercises(members) }
                })
                if (group.size > 1) add(MenuItem("Deshacer superserie", Icons.Outlined.LinkOff) {
                    app.scope.launch { app.db.workouts().updateExercises(group.map { entries[it].entry.copy(superset = null) }) }
                })
                add(MenuItem("Quitar del entreno", Icons.Outlined.Delete, danger = true) { dialog = EntryDialog.Delete })
            })
        },
    ) { padding ->
        HorizontalPager(pager, Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()), key = { entries.getOrNull(it)?.entry?.id ?: it }) { page ->
            entries.getOrNull(page)?.let { row ->
                EntryPage(
                    app, data.workout, row, settings,
                    onIllustration = { chooseIllustration(row) }, onSaved = ::afterSet, onFinish = ::finishExercise,
                )
            }
        }
    }

    val close = { dialog = null }
    val entry = current.entry
    when (dialog) {
        null -> Unit
        EntryDialog.RestWork -> RestPickerDialog("Descanso entre series", entry.rests.work ?: settings.restWorkSec, "Usar el global", close) {
            save(entry.copy(rests = entry.rests.copy(work = it)))
        }
        EntryDialog.RestWarmup -> RestPickerDialog("Descanso de calentamiento", entry.rests.warmup ?: settings.restWarmupSec, "Usar el global", close) {
            save(entry.copy(rests = entry.rests.copy(warmup = it)))
        }
        EntryDialog.RestAfter -> RestPickerDialog("Descanso al terminar", entry.rests.afterExercise ?: settings.restAfterExerciseSec, "Usar el global", close) {
            save(entry.copy(rests = entry.rests.copy(afterExercise = it)))
        }
        EntryDialog.Tracks -> TracksDialog(entry.tracks, close) { save(entry.copy(tracks = it)) }
        EntryDialog.Delete -> ConfirmDialog("Quitar ejercicio", "Se borrarán las series que hayas registrado de ${current.exercise.name}.", "Quitar", close) {
            app.scope.launch { app.db.workouts().deleteExercise(entry) }
        }
    }
}

private enum class EntryDialog { RestWork, RestWarmup, RestAfter, Tracks, Delete }

/** Índices contiguos de la superserie a la que pertenece [index]; solo él si no hay. */
internal fun groupOf(entries: List<WorkoutExerciseFull>, index: Int): List<Int> {
    val n = entries[index].entry.superset ?: return listOf(index)
    var a = index
    var b = index
    while (a > 0 && entries[a - 1].entry.superset == n) a--
    while (b < entries.lastIndex && entries[b + 1].entry.superset == n) b++
    return (a..b).toList()
}

private data class Typed(val kg: Double?)

/** Clase sin equals: tocar dos veces la misma serie la vuelve a copiar. */
private class Picked(val set: WorkoutSet, val suggested: Boolean = false)

@Composable
private fun EntryPage(
    app: App, workout: Workout, row: WorkoutExerciseFull, settings: AppSettings,
    onIllustration: () -> Unit, onSaved: (Int?) -> Unit, onFinish: () -> Unit,
) {
    val dao = app.db.workouts()
    val previous by remember(
        row.entry.id, row.exercise.id, row.entry.referenceId, workout.id, workout.startedAt, workout.dayId, workout.name,
    ) { app.workouts.reference(workout, row.entry).map { it to true } }
        .collectAsStateWithLifecycle(null to false)
    val history by remember(row.exercise.id) {
        dao.setRowsOf(row.exercise.id).map { rows -> Records.of(rows.filter { it.workoutId != workout.id && it.startedAt < workout.startedAt }) }
    }.collectAsStateWithLifecycle(null)
    val (reference, loaded) = previous
    val last = reference?.row
    val advice = rememberAdvice(row, settings, reference)
    var choosing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<WorkoutSet?>(null) }

    var picked by remember(row.sets.size, last?.entry?.id) { mutableStateOf<Picked?>(null) }
    val matched = remember(row.sets, last) { matchSets(row.sets, last?.sets.orEmpty()) }

    // La serie nueva parte de su equivalente de la sesión de referencia; si no la hay, de la anterior de hoy.
    val ghost = if (editing == null) picked?.set ?: matched.pending.firstOrNull() else null
    val seed = editing ?: ghost ?: row.sets.lastOrNull()
    // Con [ghost], no con [seed]: los números de grupo de hoy y de la referencia no son comparables.
    val continues = matched.continuesGroup(ghost)
    val joins = { set: WorkoutSet -> continues && set.isWork == row.sets.last().isWork }

    val art = illustrations()
    val entryKey = workoutKey(row.entry.id)
    val illustration = art.resolve(row.exercise.id, row.exercise.catalogKey, entryKey)
    val scene = illustration?.takeIf { row.entry.tracks.weight && art.photo(row.exercise, entryKey) == null }
        ?.let { art.plates.scenes[it] }
    /** Lo que se está escribiendo en el editor; hasta que lo diga, el de la serie de partida. */
    var typed by remember(row.entry.id) { mutableStateOf<Typed?>(null) }
    val density = LocalDensity.current
    val tall = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } >= 640.dp
    // Con el teclado o con letra grande, el editor necesita ese sitio.
    val pinned = tall && density.fontScale <= 1.3f && WindowInsets.ime.getBottom(density) == 0
    val stripInList by rememberUpdatedState(scene != null && !pinned)
    val strip = @Composable {
        if (scene != null) PlateStrip(
            row.exercise, illustration, scene, typed.let { if (it == null) seed?.weightKg else it.kg },
            settings.weightUnit, onIllustration,
        ) { app.scope.launch { app.db.exercises().setBarWeight(row.exercise.id, it) } }
    }

    val list = rememberLazyListState()
    var seen by remember { mutableIntStateOf(row.sets.size) }
    LaunchedEffect(row.sets.size) {
        if (row.sets.size == seen) return@LaunchedEffect
        seen = row.sets.size
        val next = matched.pending.firstOrNull() ?: return@LaunchedEffect
        if (row.sets.isEmpty()) return@LaunchedEffect
        // Hasta el siguiente fotograma la lista no ha medido la serie nueva.
        withFrameNanos {}
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == "g${next.id}" }
        // Las series de hoy empiezan en el elemento 1, tras la línea de referencia; en el 2 si la franja va en la lista.
        if (item == null || item.offset < info.viewportStartOffset || item.offset + item.size > info.viewportEndOffset) {
            list.animateScrollToItem(row.sets.size + if (stripInList) 1 else 0)
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (pinned) strip()
        LazyColumn(Modifier.weight(1f), state = list) {
            // Todos con clave: la franja entra y sale de la lista sin que la nota pierda el foco.
            if (scene != null && !pinned) item(key = "discos") { strip() }
            item(key = "referencia") {
                val small = MaterialTheme.typography.bodySmall
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                val padded = Modifier.padding(horizontal = Gutter).padding(bottom = 4.dp)
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (scene == null) EditableBadge(
                            row.exercise, entryKey, onIllustration, Modifier.padding(start = Gutter, top = 4.dp, bottom = 4.dp),
                        )
                        if (reference != null) ReferenceLine(reference, Modifier.weight(1f)) { choosing = true }
                        else if (row.sets.isEmpty()) Text(
                            "Guarda la primera serie y empezará el descanso.",
                            Modifier.weight(1f).padding(horizontal = Gutter), color = muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (row.exercise.note.isNotBlank()) Text(row.exercise.note, padded, style = small, color = muted)
                    val then = last?.entry?.note.orEmpty()
                    if (then.isNotBlank()) Text("Nota de entonces: $then", padded, style = small, color = muted)
                }
            }
            val best = row.sets.filter { it.beats(history) }.maxByOrNull { it.weightKg?.let { w -> Calc.oneRepMax(w, it.reps ?: 0.0) } ?: 0.0 }
            val bars = groupBars(row.sets)
            itemsIndexed(row.sets, key = { _, s -> "s${s.id}" }) { i, set ->
                val number = if (set.isWork) row.sets.take(i + 1).seriesCount() else null
                SetRowView(
                    number, set, matched.previous[i], settings.weightUnit,
                    bars[set.id], set.id == best?.id, set.id == editing?.id,
                ) {
                    picked = null
                    editing = if (editing?.id == set.id) null else set
                }
            }
            val lastSets = last?.sets.orEmpty()
            val lastBars = groupBars(lastSets)
            val suggestion = advice?.suggestion
            val next = if (suggestion == null) null else matched.pending.firstOrNull { it.isWork }
            items(matched.pending, key = { "g${it.id}" }) { set ->
                val number = if (set.isWork) lastSets.take(lastSets.indexOfFirst { it.id == set.id } + 1).seriesCount() else null
                val own = suggestion?.takeIf { set.id == next?.id }
                val applied = own != null && picked?.suggested == true && picked?.set?.id == set.id
                GhostRowView(
                    number, set, settings.weightUnit, lastBars[set.id], editing == null && seed?.id == set.id,
                    suggestion = own?.let { suggestionText(it, set, settings.weightUnit) },
                    reason = own?.let { reason(it, settings.weightUnit) }, applied = applied,
                ) {
                    editing = null
                    // Tocar otra vez la sugerencia aplicada vuelve a lo de entonces.
                    picked = if (own == null || applied) Picked(set)
                    else Picked(set.copy(weightKg = own.weightKg ?: set.weightKg, reps = own.reps.toDouble()), suggested = true)
                }
            }
            item(key = "descanso") {
                Box(Modifier.padding(horizontal = Gutter, vertical = 8.dp)) {
                    Tag("Descanso ${Fmt.clock((row.entry.rests.work ?: settings.restWorkSec).toLong())}")
                }
            }
            if (row.sets.isNotEmpty() || lastSets.isNotEmpty()) item(key = "resumen") {
                val day = reference?.session?.startedAt?.let(Fmt::day).orEmpty()
                Box(Modifier.padding(top = 12.dp)) { SetsSummary(row.sets, lastSets, day, settings.weightUnit) }
            }
            item(key = "nota") {
                var note by remember(row.entry.id) { mutableStateOf(row.entry.note) }
                NoteField(note, { note = it; app.scope.launch { dao.updateExercise(row.entry.copy(note = it)) } }, "Nota del ejercicio", Modifier.padding(Gutter))
                if (row.sets.isNotEmpty() && row.entry.finishedAt == null && workout.status == WorkoutStatus.ACTIVE) {
                    OutlinedButton(onFinish, Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(bottom = 16.dp)) { Text("Terminar ejercicio") }
                }
            }
        }
        if (loaded) SetEditor(
            row, seed, editing, settings,
            picked = picked,
            stepKg = advice?.stepKg,
            best = history?.oneRepMax,
            planned = Calc.targetSets(row.entry.target),
            joins = joins,
            onWeight = { typed = Typed(it) },
            onCancel = { editing = null },
            onDelete = { app.scope.launch { dao.deleteSet(it) }; editing = null },
            onGroup = { app.scope.launch { dao.updateSets(it) }; editing = null },
            onSave = { values ->
                val edited = editing
                if (edited != null) {
                    app.scope.launch { dao.updateSet(values.copy(id = edited.id, completedAt = edited.completedAt)) }
                    editing = null
                } else {
                    // En un entreno pasado las series se encadenan desde su hora de inicio.
                    val at = if (workout.status == WorkoutStatus.ACTIVE) System.currentTimeMillis()
                    else (row.sets.lastOrNull()?.completedAt ?: workout.startedAt) + 1000
                    app.scope.launch {
                        app.workouts.addSet(values.copy(completedAt = at), row.sets, grouped = joins(values))
                        if (row.entry.finishedAt != null) dao.updateExercise(row.entry.copy(finishedAt = null))
                    }
                    onSaved(values.effort)
                }
            },
        )
    }
    if (choosing && reference != null) ReferenceSheet(
        app, workout, row.entry, reference, settings.weightUnit, onDismiss = { choosing = false },
    ) { app.scope.launch { dao.setReference(row.entry.id, it) } }
}

private fun WorkoutSet.beats(old: Records?): Boolean {
    if (old == null || effort == Effort.WARMUP.value) return false
    val mine = Records.of(listOf(this))
    fun better(a: Double?, b: Double?) = a != null && b != null && a > b + 1e-6
    return better(mine.oneRepMax, old.oneRepMax) || better(mine.maxWeight, old.maxWeight) ||
        (weightKg == null && better(mine.maxReps, old.maxReps)) ||
        better(mine.maxTimeSec?.toDouble(), old.maxTimeSec?.toDouble()) || better(mine.maxDistanceM, old.maxDistanceM)
}

@Composable
private fun SetEditor(
    row: WorkoutExerciseFull, seed: WorkoutSet?, editing: WorkoutSet?, settings: AppSettings, planned: Int?, picked: Any?, stepKg: Double?, best: Double?,
    joins: (WorkoutSet) -> Boolean, onWeight: (Double?) -> Unit,
    onCancel: () -> Unit, onDelete: (WorkoutSet) -> Unit, onGroup: (List<WorkoutSet>) -> Unit, onSave: (WorkoutSet) -> Unit,
) {
    val unit = settings.weightUnit
    val tracks = row.entry.tracks
    val focus = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    // Se rellena otra vez al guardar o al elegir una serie para editar o copiar.
    val stamp = listOf(row.entry.id, row.sets.size, seed?.id, editing?.id, picked)
    var weight by remember(stamp, unit) { mutableStateOf(seed?.weightKg?.let { Fmt.parse(Fmt.num(it * unit.perKg)) }) }
    var reps by remember(stamp) { mutableStateOf(seed?.reps) }
    var minutes by remember(stamp) { mutableStateOf(seed?.timeSec?.let { it / 60.0 }) }
    var distance by remember(stamp) { mutableStateOf(seed?.distanceM) }
    var effort by remember(stamp) { mutableStateOf(seed?.effort) }

    val values = WorkoutSet(
        workoutExerciseId = row.entry.id,
        weightKg = weight?.takeIf { tracks.weight }?.let { Fmt.toKg(it, unit) },
        reps = reps?.takeIf { tracks.reps },
        timeSec = minutes?.takeIf { tracks.time }?.let { Math.round(it * 60).toInt() },
        distanceM = distance?.takeIf { tracks.distance },
        effort = effort,
        note = editing?.note.orEmpty(),
        setGroup = editing?.setGroup,
    )
    LaunchedEffect(values.weightKg) { onWeight(values.weightKg) }
    val ready = (values.reps ?: 0.0) > 0 || (values.timeSec ?: 0) > 0 || (values.distanceM ?: 0.0) > 0 ||
        (!tracks.reps && !tracks.time && !tracks.distance && values.weightKg != null)

    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = zero, bottomEnd = zero), shadowElevation = 8.dp) {
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val weightStep = stepKg?.let { Fmt.parse(Fmt.num(it * unit.perKg)) } ?: settings.weightStep
            if (tracks.weight) NumberStepper("Peso, ${unit.label}", weight, weightStep, { weight = it }, suffix = unit.label)
            if (tracks.reps) NumberStepper("Repeticiones", reps, settings.repsStep, { reps = it }, suffix = "reps")
            if (tracks.time) NumberStepper("Tiempo, min", minutes, settings.timeStepSec / 60.0, { minutes = it }, suffix = "min")
            if (tracks.distance) NumberStepper("Distancia, m", distance, settings.distanceStepM, { distance = it }, suffix = "m")
            if (tracks.weight && tracks.reps) LiveStats(values.weightKg, values.reps, best, unit)
            EffortPicker(effort) { effort = if (effort == it) null else it }
            // La versión guardada, no la copia que se tomó al abrir la edición.
            val saved = row.sets.indexOfFirst { it.id == editing?.id }
            if (saved >= 0) {
                val set = row.sets[saved]
                val join = if (saved > 0 && row.sets[saved - 1].isWork == set.isWork) joinWithPrevious(row.sets, set) else emptyList()
                val split = splitGroup(row.sets, set)
                if (join.isNotEmpty() || split.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (join.isNotEmpty()) GroupButton("Agrupar con la anterior", Icons.Outlined.Link) { onGroup(join) }
                    if (split.size > 1) GroupButton("Separar grupo", Icons.Outlined.LinkOff) { onGroup(split) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (editing != null) {
                    IconButton({ onDelete(editing) }) { Icon(Icons.Outlined.Delete, "Borrar serie", tint = MaterialTheme.colorScheme.error) }
                    TextButton(onCancel) { Text("Cancelar") }
                }
                Button(
                    {
                        focus.clearFocus()
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onSave(values)
                    },
                    Modifier.weight(1f).heightIn(min = 52.dp), enabled = ready,
                ) {
                    val n = row.sets.seriesCount() + if (joins(values)) 0 else 1
                    Text(
                        when {
                            editing != null -> "Guardar cambios"
                            !values.isWork -> "Guardar calentamiento"
                            planned != null && n <= planned -> "Guardar serie $n de $planned"
                            else -> "Guardar serie $n"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    TextButton(onClick) {
        Icon(icon, null, Modifier.size(18.dp))
        Text(label, Modifier.padding(start = 8.dp))
    }
}

private val zero = androidx.compose.foundation.shape.CornerSize(0.dp)

@Composable
private fun EffortPicker(value: Int?, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Effort.entries.forEach { e ->
            val on = value == e.value
            val color = MaterialTheme.gym.effort(e)
            Box(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                    .background(if (on) color.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(role = Role.RadioButton) { onPick(e.value) }.semantics { selected = on }.heightIn(min = 48.dp),
                Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(width = 18.dp, height = 4.dp).background(color, CircleShape))
                    Text(e.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
    }
}

/** Qué columnas se registran. Al menos una. */
@Composable
fun TracksDialog(value: Tracks, onDismiss: () -> Unit, onSave: (Tracks) -> Unit) {
    var t by remember { mutableStateOf(value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Qué se mide") },
        text = {
            Column {
                @Composable fun line(label: String, on: Boolean, change: (Boolean) -> Unit) = Row(
                    Modifier.fillMaxWidth().clickable { change(!on) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                ) { Checkbox(on, null); Text(label, Modifier.padding(start = 12.dp)) }
                line("Peso", t.weight) { t = t.copy(weight = it) }
                line("Repeticiones", t.reps) { t = t.copy(reps = it) }
                line("Tiempo", t.time) { t = t.copy(time = it) }
                line("Distancia", t.distance) { t = t.copy(distance = it) }
            }
        },
        confirmButton = {
            TextButton({ onSave(t); onDismiss() }, enabled = t.weight || t.reps || t.time || t.distance) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}
