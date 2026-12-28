@file:Suppress("DEPRECATION") // BasicTextField por valor: aquí basta y es más simple que TextFieldState

package dev.appgym.ui.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.continuesGroup
import dev.appgym.domain.isWork
import dev.appgym.domain.matchSets
import dev.appgym.domain.seriesCount
import dev.appgym.domain.workoutKey
import dev.appgym.ui.components.AccentZone
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Illustration
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.RestPickerDialog
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Segments
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.photo
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.components.state
import dev.appgym.ui.library.SquareMark
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.nav.WorkoutExerciseRoute
import dev.appgym.ui.theme.gym
import dev.appgym.ui.week.StatusIcons
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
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

    val planned = Calc.targetSets(current.entry.target)
    val doneWork = current.sets.seriesCount()
    val subtitle = buildString {
        if (entries.size > 1) append("${index + 1} de ${entries.size}")
        if (group.size > 1) {
            if (isNotEmpty()) append(" · ")
            append("Superserie")
        }
    }.ifEmpty { null }

    Screen(
        current.exercise.name,
        onBack = { nav.popBackStack() },
        subtitle = subtitle,
        actions = {
            if (planned != null && planned > 0) {
                Text(
                    "${minOf(doneWork + 1, planned)}/$planned",
                    Modifier.padding(end = 4.dp),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            OverflowMenu(buildList {
                add(MenuItem("Resultados anteriores", Icons.Outlined.Insights) { nav.navigate(ExerciseStatsRoute(current.exercise.id)) })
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
        HorizontalPager(
            pager,
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
            key = { entries.getOrNull(it)?.entry?.id ?: it },
        ) { page ->
            entries.getOrNull(page)?.let { row ->
                EntryPage(
                    app, data.workout, row, settings,
                    onStats = { nav.navigate(ExerciseStatsRoute(row.exercise.id)) },
                    onSaved = ::afterSet,
                    onFinish = ::finishExercise,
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

/** Clase sin equals: tocar dos veces la misma serie la vuelve a copiar. */
private class Picked(val set: WorkoutSet, val suggested: Boolean = false)

private enum class PrimaryMetric { WEIGHT, REPS, TIME, DISTANCE }

private fun primaryMetric(tracks: Tracks): PrimaryMetric = when {
    tracks.weight -> PrimaryMetric.WEIGHT
    tracks.reps -> PrimaryMetric.REPS
    tracks.time -> PrimaryMetric.TIME
    else -> PrimaryMetric.DISTANCE
}

private class RecordCelebration(
    val exercise: String,
    val artId: String?,
    val barKg: Double?,
    val set: WorkoutSet,
    val unit: WeightUnit,
    val from: Double,
    val to: Double,
    val unitSuffix: String,
    val beforeText: String,
)

@Composable
private fun EntryPage(
    app: App, workout: Workout, row: WorkoutExerciseFull, settings: AppSettings,
    onStats: () -> Unit, onSaved: (Int?) -> Unit, onFinish: () -> Unit,
) {
    val dao = app.db.workouts()
    val previous by remember(
        row.entry.id, row.exercise.id, row.entry.referenceId, workout.id, workout.startedAt,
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
    var celebration by remember { mutableStateOf<RecordCelebration?>(null) }

    var picked by remember(row.sets.size, last?.entry?.id) { mutableStateOf<Picked?>(null) }
    val matched = remember(row.sets, last) { matchSets(row.sets, last?.sets.orEmpty()) }

    // La serie nueva parte de su equivalente de la sesión de referencia; si no la hay, de la anterior de hoy.
    val ghost = if (editing == null) picked?.set ?: matched.pending.firstOrNull() else null
    val seed = editing ?: ghost ?: row.sets.lastOrNull()
    val continues = matched.continuesGroup(ghost)
    val joins = { set: WorkoutSet -> continues && set.isWork == row.sets.last().isWork }

    val unit = settings.weightUnit
    val tracks = row.entry.tracks
    val primary = primaryMetric(tracks)
    val focus = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val stamp = listOf(row.entry.id, row.sets.size, seed?.id, editing?.id, picked, loaded)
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
    val ready = (values.reps ?: 0.0) > 0 || (values.timeSec ?: 0) > 0 || (values.distanceM ?: 0.0) > 0 ||
        (!tracks.reps && !tracks.time && !tracks.distance && values.weightKg != null)

    val art = illustrations()
    val entryKey = workoutKey(row.entry.id)
    val illustration = art.resolve(row.exercise.id, row.exercise.catalogKey, entryKey)
    val scene = illustration?.takeIf { tracks.weight && art.photo(row.exercise, entryKey) == null }
        ?.let { art.plates.scenes[it] }
    val weightStep = advice?.stepKg?.let { Fmt.parse(Fmt.num(it * unit.perKg)) } ?: settings.weightStep
    val planned = Calc.targetSets(row.entry.target)
    val workDone = row.sets.seriesCount()
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val restLabel = "Descanso ${Fmt.clock((row.entry.rests.work ?: settings.restWorkSec).toLong())}"

    val list = rememberLazyListState()
    var seen by remember { mutableIntStateOf(row.sets.size) }
    LaunchedEffect(row.sets.size) {
        if (row.sets.size == seen) return@LaunchedEffect
        seen = row.sets.size
        val next = matched.pending.firstOrNull() ?: return@LaunchedEffect
        if (row.sets.isEmpty()) return@LaunchedEffect
        withFrameNanos {}
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.key == "g${next.id}" }
        if (item == null || item.offset < info.viewportStartOffset || item.offset + item.size > info.viewportEndOffset) {
            list.animateScrollToItem(row.sets.size)
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (planned != null && planned > 0) {
            Segments(workDone, planned, Modifier.padding(horizontal = Gutter).padding(bottom = 8.dp))
        }
        if (loaded) {
            // La métrica principal va en la única zona de acento de la pantalla.
            AccentZone(padding = PaddingValues(horizontal = Gutter, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        when (primary) {
                            PrimaryMetric.WEIGHT -> {
                                HeroNumberField(weight, unit.label, "Peso, ${unit.label}", { weight = it }, size = 96.dp)
                                if (scene != null) {
                                    InlinePlates(row.exercise, scene, values.weightKg, unit) {
                                        app.scope.launch { app.db.exercises().setBarWeight(row.exercise.id, it) }
                                    }
                                } else {
                                    Text(
                                        row.exercise.equipment.label,
                                        Modifier.padding(top = 4.dp),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                            }
                            PrimaryMetric.REPS -> HeroNumberField(reps, "reps", "Repeticiones", { reps = it }, prefix = "×", size = 96.dp)
                            PrimaryMetric.TIME -> HeroNumberField(minutes, "min", "Tiempo, min", { minutes = it }, size = 96.dp)
                            PrimaryMetric.DISTANCE -> HeroNumberField(distance, "m", "Distancia, m", { distance = it }, size = 96.dp)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val inc: () -> Unit = {
                            when (primary) {
                                PrimaryMetric.WEIGHT -> weight = (weight ?: 0.0) + weightStep
                                PrimaryMetric.REPS -> reps = (reps ?: 0.0) + settings.repsStep
                                PrimaryMetric.TIME -> minutes = (minutes ?: 0.0) + settings.timeStepSec / 60.0
                                PrimaryMetric.DISTANCE -> distance = (distance ?: 0.0) + settings.distanceStepM
                            }
                        }
                        val dec: () -> Unit = {
                            when (primary) {
                                PrimaryMetric.WEIGHT -> weight = ((weight ?: 0.0) - weightStep).coerceAtLeast(0.0)
                                PrimaryMetric.REPS -> reps = ((reps ?: 0.0) - settings.repsStep).coerceAtLeast(0.0)
                                PrimaryMetric.TIME -> minutes = ((minutes ?: 0.0) - settings.timeStepSec / 60.0).coerceAtLeast(0.0)
                                PrimaryMetric.DISTANCE -> distance = ((distance ?: 0.0) - settings.distanceStepM).coerceAtLeast(0.0)
                            }
                        }
                        StepSquare(Icons.Outlined.Add, "Subir", inc, onObi = true)
                        StepSquare(Icons.Outlined.Remove, "Bajar", dec, onObi = true)
                    }
                }
            }
            if (tracks.reps && primary != PrimaryMetric.REPS) {
                SecondaryMetricRow(
                    value = reps, prefix = "×", unit = "reps", description = "Repeticiones",
                    onChange = { reps = it },
                    onMinus = { reps = ((reps ?: 0.0) - settings.repsStep).coerceAtLeast(0.0) },
                    onPlus = { reps = (reps ?: 0.0) + settings.repsStep },
                )
            }
            if (tracks.time && primary != PrimaryMetric.TIME) {
                SecondaryMetricRow(
                    value = minutes, prefix = "", unit = "min", description = "Tiempo, min",
                    onChange = { minutes = it },
                    onMinus = { minutes = ((minutes ?: 0.0) - settings.timeStepSec / 60.0).coerceAtLeast(0.0) },
                    onPlus = { minutes = (minutes ?: 0.0) + settings.timeStepSec / 60.0 },
                )
            }
            if (tracks.distance && primary != PrimaryMetric.DISTANCE) {
                SecondaryMetricRow(
                    value = distance, prefix = "", unit = "m", description = "Distancia, m",
                    onChange = { distance = it },
                    onMinus = { distance = ((distance ?: 0.0) - settings.distanceStepM).coerceAtLeast(0.0) },
                    onPlus = { distance = (distance ?: 0.0) + settings.distanceStepM },
                )
            }
            if (tracks.weight && tracks.reps && !imeOpen) {
                LiveStats(values.weightKg, values.reps, history?.oneRepMax, unit)
            }
        }

        LazyColumn(Modifier.weight(1f), state = list) {
            item(key = "referencia") {
                val small = MaterialTheme.typography.bodySmall
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                val padded = Modifier.padding(horizontal = Gutter, vertical = 4.dp)
                Column {
                    if (reference != null) ReferenceLine(reference) { choosing = true }
                    else if (row.sets.isEmpty()) Text(
                        "Guarda la primera serie y empezará el descanso.",
                        Modifier.padding(horizontal = Gutter, vertical = 10.dp),
                        color = muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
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
                    number, set, matched.previous[i], unit,
                    bars[set.id], set.id == best?.id, set.id == editing?.id,
                ) {
                    picked = null
                    editing = if (editing?.id == set.id) null else set
                }
            }
            val lastSets = last?.sets.orEmpty()
            val lastBars = groupBars(lastSets)
            val suggestion = advice?.suggestion
            val nextWork = if (suggestion == null) null else matched.pending.firstOrNull { it.isWork }
            itemsIndexed(matched.pending, key = { _, it -> "g${it.id}" }) { idx, set ->
                val number = if (set.isWork) lastSets.take(lastSets.indexOfFirst { it.id == set.id } + 1).seriesCount() else null
                val own = suggestion?.takeIf { set.id == nextWork?.id }
                val applied = own != null && picked?.suggested == true && picked?.set?.id == set.id
                val current = editing == null && (seed?.id == set.id || idx == 0 && picked == null)
                GhostRowView(
                    number, set, unit, lastBars[set.id], current = current,
                    restLabel = if (current) restLabel else null,
                    suggestion = own?.let { suggestionText(it, set, unit) },
                    reason = own?.let { reason(it, unit) },
                    applied = applied,
                ) {
                    editing = null
                    picked = if (own == null || applied) Picked(set)
                    else Picked(set.copy(weightKg = own.weightKg ?: set.weightKg, reps = own.reps.toDouble()), suggested = true)
                }
            }
            if (matched.pending.isEmpty() && planned != null && workDone >= planned) {
                item(key = "completas") {
                    Text(
                        "Todas las series hechas",
                        Modifier.padding(horizontal = Gutter, vertical = 12.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
            if (row.sets.isNotEmpty() || lastSets.isNotEmpty()) item(key = "resumen") {
                val day = reference?.session?.startedAt?.let(Fmt::day).orEmpty()
                SetsSummary(row.sets, lastSets, day, unit)
            }
            item(key = "nota") {
                var note by remember(row.entry.id) { mutableStateOf(row.entry.note) }
                NoteField(note, { note = it; app.scope.launch { dao.updateExercise(row.entry.copy(note = it)) } }, "Nota del ejercicio", Modifier.padding(Gutter))
                ListRow(
                    "Resultados anteriores",
                    trailing = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
                    onClick = onStats,
                )
                if (row.sets.isNotEmpty() && row.entry.finishedAt == null && workout.status == WorkoutStatus.ACTIVE) {
                    GhostButton("Terminar ejercicio", onFinish, Modifier.fillMaxWidth().padding(Gutter), small = true)
                }
            }
        }

        if (loaded) {
            val colors = MaterialTheme.colorScheme
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .ruleTop(colors.outlineVariant)
                    .navigationBarsPadding()
                    .padding(horizontal = Gutter, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EffortPicker(effort) { effort = if (effort == it) null else it }
                val saved = row.sets.indexOfFirst { it.id == editing?.id }
                if (saved >= 0) {
                    val set = row.sets[saved]
                    val join = if (saved > 0 && row.sets[saved - 1].isWork == set.isWork) joinWithPrevious(row.sets, set) else emptyList()
                    val split = splitGroup(row.sets, set)
                    if (join.isNotEmpty() || split.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (join.isNotEmpty()) GroupButton("Agrupar con la anterior", Icons.Outlined.Link) {
                            app.scope.launch { dao.updateSets(join) }
                            editing = null
                        }
                        if (split.size > 1) GroupButton("Separar grupo", Icons.Outlined.LinkOff) {
                            app.scope.launch { dao.updateSets(split) }
                            editing = null
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val edited = editing
                    if (edited != null) {
                        IconButton({ app.scope.launch { dao.deleteSet(edited) }; editing = null }) {
                            Icon(Icons.Outlined.Delete, "Borrar serie", tint = colors.error)
                        }
                        TextButton({ editing = null }) { Text("Cancelar") }
                    }
                    val n = row.sets.seriesCount() + if (joins(values)) 0 else 1
                    InkButton(
                        when {
                            edited != null -> "Guardar cambios"
                            !values.isWork -> "Guardar calentamiento"
                            planned != null && n <= planned -> "Guardar serie $n de $planned"
                            else -> "Guardar serie $n"
                        },
                        {
                            focus.clearFocus()
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            if (edited != null) {
                                app.scope.launch { dao.updateSet(values.copy(id = edited.id, completedAt = edited.completedAt)) }
                                editing = null
                            } else {
                                // En un entreno pasado las series se encadenan desde su hora de inicio.
                                val at = if (workout.status == WorkoutStatus.ACTIVE) System.currentTimeMillis()
                                else (row.sets.lastOrNull()?.completedAt ?: workout.startedAt) + 1000
                                val oldRecords = history
                                val alreadyBeaten = row.sets.any { it.beats(oldRecords) }
                                if (workout.status == WorkoutStatus.ACTIVE && !alreadyBeaten && values.beats(oldRecords)) {
                                    celebration = buildCelebration(row.exercise.name, illustration, row.exercise.barKg, values, oldRecords!!, unit)
                                }
                                app.scope.launch {
                                    app.workouts.addSet(values.copy(completedAt = at), row.sets, grouped = joins(values))
                                    if (row.entry.finishedAt != null) dao.updateExercise(row.entry.copy(finishedAt = null))
                                }
                                onSaved(values.effort)
                            }
                        },
                        Modifier.weight(1f),
                        enabled = ready,
                    )
                }
            }
        }
    }

    if (choosing && reference != null) ReferenceSheet(
        app, workout, row.entry, reference, unit, onDismiss = { choosing = false },
    ) { app.scope.launch { dao.setReference(row.entry.id, it) } }

    celebration?.let { rec -> RecordOverlay(rec) { celebration = null } }
}

private fun WorkoutSet.beats(old: Records?): Boolean {
    if (old == null || effort == Effort.WARMUP.value) return false
    val mine = Records.of(listOf(this))
    fun better(a: Double?, b: Double?) = a != null && b != null && a > b + 1e-6
    return better(mine.oneRepMax, old.oneRepMax) || better(mine.maxWeight, old.maxWeight) ||
        (weightKg == null && better(mine.maxReps, old.maxReps)) ||
        better(mine.maxTimeSec?.toDouble(), old.maxTimeSec?.toDouble()) || better(mine.maxDistanceM, old.maxDistanceM)
}

private fun buildCelebration(
    name: String, artId: String?, barKg: Double?, set: WorkoutSet, old: Records, unit: WeightUnit,
): RecordCelebration {
    val mine = Records.of(listOf(set))
    val w = set.weightKg
    val r = set.reps
    return when {
        w != null && old.maxWeight != null && w > old.maxWeight + 1e-6 -> RecordCelebration(
            name, artId, barKg, set, unit,
            from = old.maxWeight * unit.perKg, to = w * unit.perKg,
            unitSuffix = " ${unit.label}" + (r?.let { " × ${Fmt.num(it)}" }.orEmpty()),
            beforeText = "$name · antes ${Fmt.weight(old.maxWeight, unit)}",
        )
        mine.oneRepMax != null && old.oneRepMax != null && mine.oneRepMax > old.oneRepMax + 1e-6 -> RecordCelebration(
            name, artId, barKg, set, unit,
            from = old.oneRepMax * unit.perKg, to = mine.oneRepMax * unit.perKg,
            unitSuffix = " ${unit.label} 1RM",
            beforeText = "$name · antes ${Fmt.oneRepMax(old.oneRepMax, unit)}",
        )
        r != null && old.maxReps != null && r > old.maxReps + 1e-6 -> RecordCelebration(
            name, artId, barKg, set, unit,
            from = old.maxReps, to = r,
            unitSuffix = " reps",
            beforeText = "$name · antes ${Fmt.num(old.maxReps)} reps",
        )
        set.distanceM != null && old.maxDistanceM != null && set.distanceM > old.maxDistanceM + 1e-6 -> RecordCelebration(
            name, artId, barKg, set, unit,
            from = old.maxDistanceM, to = set.distanceM,
            unitSuffix = " m",
            beforeText = "$name · antes ${Fmt.distance(old.maxDistanceM)}",
        )
        else -> RecordCelebration(
            name, artId, barKg, set, unit,
            from = (old.maxTimeSec ?: 0).toDouble(), to = (set.timeSec ?: 0).toDouble(),
            unitSuffix = " s",
            beforeText = "$name · nuevo récord",
        )
    }
}

/** Cifra enorme editable al tocar: encoge hasta caber en una línea, con la unidad pegada a la línea base. */
@Composable
private fun HeroNumberField(
    value: Double?, unit: String, description: String, onChange: (Double?) -> Unit,
    prefix: String = "", size: Dp = 96.dp,
) {
    val ink = LocalContentColor.current
    var field by remember { mutableStateOf(TextFieldValue(value?.let { Fmt.num(it) }.orEmpty())) }
    LaunchedEffect(value) {
        if (Fmt.parse(field.text) != value) field = TextFieldValue(value?.let { Fmt.num(it) }.orEmpty())
    }
    val shown = field.text.ifEmpty { "0" }
    val measurer = rememberTextMeasurer()
    val base = MaterialTheme.typography.displayLarge.copy(letterSpacing = (-0.018).em, fontFeatureSettings = "tnum")
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val small = 0.25f
        val fitted = remember(prefix, shown, unit, constraints.maxWidth, size, density) {
            fun wide(t: String) = measurer.measure(t, base.copy(fontSize = 100.sp), maxLines = 1, softWrap = false, density = Density(1f, 1f)).size.width / 100f
            val total = wide(prefix + shown) + if (unit.isEmpty()) 0f else wide(unit) * small + 0.08f
            minOf(with(density) { size.toPx() }, constraints.maxWidth / total.coerceAtLeast(0.1f) * 0.96f)
        }
        val letter = with(density) { fitted.toSp() }
        val unitSize = with(density) { (fitted * small).coerceAtLeast(18.sp.toPx()).toSp() }
        val style = base.copy(fontSize = letter, lineHeight = 0.82.em, color = ink)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            if (prefix.isNotEmpty()) Text(prefix, Modifier.alignByBaseline(), style = style, maxLines = 1, softWrap = false)
            BasicTextField(
                value = field,
                onValueChange = { new ->
                    if (new.text.length <= 7 && new.text.all { it.isDigit() || it == ',' || it == '.' }) {
                        field = new
                        onChange(Fmt.parse(new.text))
                    }
                },
                modifier = Modifier
                    .alignByBaseline()
                    .width(IntrinsicSize.Min)
                    .semantics { contentDescription = description }
                    .onFocusChanged { if (it.isFocused) field = field.copy(selection = TextRange(0, field.text.length)) },
                textStyle = style,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                singleLine = true,
                cursorBrush = SolidColor(ink),
                decorationBox = { inner ->
                    Box {
                        if (field.text.isEmpty()) Text("–", style = style, color = ink.copy(alpha = 0.45f))
                        inner()
                    }
                },
            )
            if (unit.isNotEmpty()) Text(
                unit,
                Modifier.alignByBaseline().padding(start = 6.dp),
                style = base.copy(fontSize = unitSize, letterSpacing = 0.em, color = ink),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun SecondaryMetricRow(
    value: Double?, prefix: String, unit: String, description: String,
    onChange: (Double?) -> Unit, onMinus: () -> Unit, onPlus: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.weight(1f)) {
            HeroNumberField(value, unit, description, onChange, prefix = prefix, size = 62.dp)
        }
        StepSquare(Icons.Outlined.Remove, "Menos $description", onMinus, onObi = false)
        StepSquare(Icons.Outlined.Add, "Más $description", onPlus, onObi = false)
    }
}

@Composable
private fun StepSquare(icon: ImageVector, description: String, onClick: () -> Unit, onObi: Boolean) {
    val border = if (onObi) LocalContentColor.current else MaterialTheme.colorScheme.outline
    val tint = if (onObi) LocalContentColor.current else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .size(48.dp)
            .border(1.5.dp, border)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint) }
}

@Composable
private fun GroupButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    TextButton(onClick) {
        Icon(icon, null, Modifier.size(18.dp))
        Text(label, Modifier.padding(start = 8.dp))
    }
}

/** Cinco celdas contiguas, cada una con su color abajo; la elegida se llena de él. */
@Composable
private fun EffortPicker(value: Int?, onPick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val line = colors.outline
    val dark = if (gym.ink.luminance() < 0.5f) gym.ink else gym.onInk
    val light = if (dark == gym.ink) gym.onInk else gym.ink
    Row(Modifier.fillMaxWidth().border(1.dp, line).padding(1.dp).height(IntrinsicSize.Min)) {
        Effort.entries.forEachIndexed { i, e ->
            val on = value == e.value
            val color = gym.effort(e)
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(line))
            Column(
                Modifier.weight(1f).background(if (on) color else colors.background)
                    .clickable(role = Role.RadioButton) { onPick(e.value) }.semantics { selected = on }.heightIn(min = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.weight(1f).heightIn(min = 40.dp), Alignment.Center) {
                    Text(
                        e.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            !on -> colors.onSurface
                            color.luminance() > 0.18f -> dark
                            else -> light
                        },
                        textAlign = TextAlign.Center, maxLines = 1,
                    )
                }
                Box(Modifier.fillMaxWidth().height(4.dp).background(color))
            }
        }
    }
}

/** La única pantalla a todo color: celebra un récord nuevo con golpe de barra y magnesio. */
@Composable
private fun RecordOverlay(record: RecordCelebration, onDismiss: () -> Unit) {
    val gym = MaterialTheme.gym
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1100, easing = LinearEasing)) }
    val t = progress.value * 1100f
    val hit = 240f
    val f = (t / hit).coerceIn(0f, 1f)
    val dropY = if (t < hit) -340f * (1f - f * f) else -14f * sin(PI * ((t - hit) / 180f).coerceIn(0f, 1f)).toFloat()
    val rot = if (t < hit) -3f * (1f - f * f) else -0.8f * sin(PI * ((t - hit) / 180f).coerceIn(0f, 1f)).toFloat()
    val shake = if (t > hit) exp(-(t - hit) / 90f) * cos((t - hit) / 22f) * 6f else 0f
    val slamP = ((t - hit) / 180f).coerceIn(0f, 1f)
    val slamScale = if (slamP >= 1f) 1f else 1.45f - 0.45f * (1f - 2f.pow(-10f * slamP))
    val numP = ((t - hit - 100f) / 360f).coerceIn(0f, 1f)
    val shown = record.from + (record.to - record.from) * (1f - (1f - numP).pow(3))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        StatusIcons(gym.onObi)
        CompositionLocalProvider(LocalContentColor provides gym.onObi) {
            Box(Modifier.fillMaxSize().background(gym.obi).safeDrawingPadding()) {
                // Ilustración y magnesio con golpe al caer.
                Box(Modifier.fillMaxSize().graphicsLayer { translationY = shake }) {
                    val drawId = record.artId ?: "peso_muerto"
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 86.dp)
                            .size(340.dp)
                            .graphicsLayer { translationY = dropY; rotationZ = rot },
                    ) {
                        Illustration(
                            drawId, onObi = true, Modifier.fillMaxSize(), small = false,
                            weightKg = record.set.weightKg, barKg = record.barKg,
                        )
                    }
                    if (t > hit) ChalkPuffs(((t - hit) / 650f).coerceIn(0f, 1f), gym.onObi)
                }
                Column(Modifier.fillMaxSize().padding(horizontal = Gutter, vertical = 20.dp)) {
                    Box(Modifier.graphicsLayer {
                        alpha = if (t < hit) 0f else 1f
                        scaleX = slamScale
                        scaleY = slamScale
                    }) {
                        BigTitle("Récord", maxHeight = 136.dp)
                    }
                    if (t > hit + 60f) {
                        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
                            Text(
                                Fmt.num(shown, if (record.to % 1.0 == 0.0 && record.from % 1.0 == 0.0) 0 else 1),
                                Modifier.alignByBaseline(),
                                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                            )
                            Text(
                                record.unitSuffix,
                                Modifier.alignByBaseline().padding(start = 4.dp),
                                style = MaterialTheme.typography.headlineLarge,
                            )
                        }
                        Text(record.beforeText, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                        shape = RectangleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = gym.onObi, contentColor = gym.obi),
                    ) {
                        Text("SEGUIR", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp))
                    }
                }
            }
        }
    }
}

/** Nubes planas de magnesio con contorno negro al caer la barra. */
@Composable
private fun ChalkPuffs(progress: Float, outline: Color) {
    val alpha = (1f - progress).coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxSize()) {
        val baseY = size.height - 125.dp.toPx()
        val seeds = listOf(
            Triple(0.18f, -1f, 22f), Triple(0.24f, -0.6f, 15f), Triple(0.29f, -0.2f, 18f),
            Triple(0.71f, 0.2f, 18f), Triple(0.77f, 0.6f, 15f), Triple(0.83f, 1f, 22f),
        )
        seeds.forEachIndexed { i, (xFrac, dir, radius) ->
            val ease = 1f - (1f - progress).pow(2)
            val cx = size.width * xFrac + dir * ease * 46.dp.toPx()
            val cy = baseY - ease * (22 + (i % 3) * 14).dp.toPx()
            val r = (radius * (0.6f + 0.6f * ease)).dp.toPx()
            drawCircle(Color.White.copy(alpha = alpha * 0.92f), r, Offset(cx, cy))
            drawCircle(outline.copy(alpha = alpha), r, Offset(cx, cy), style = Stroke(2.dp.toPx()))
        }
    }
}

/** Qué columnas se registran. Al menos una. */
@Composable
fun TracksDialog(value: Tracks, onDismiss: () -> Unit, onSave: (Tracks) -> Unit) {
    var t by remember { mutableStateOf(value) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = "Qué se mide",
        text = {
            Column {
                @Composable fun line(label: String, on: Boolean, change: (Boolean) -> Unit) = Row(
                    Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox, onValueChange = change).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { SquareMark(on); Text(label, Modifier.padding(start = 16.dp)) }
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
