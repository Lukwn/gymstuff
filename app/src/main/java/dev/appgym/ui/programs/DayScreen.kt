package dev.appgym.ui.programs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.PlanExercise
import dev.appgym.data.db.PlanExerciseFull
import dev.appgym.data.db.ProgramDay
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.domain.Fmt
import dev.appgym.domain.planKey
import dev.appgym.ui.components.CartelPoster
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.PosterArt
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.appFieldColors
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.heaviestWeight
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.photo
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.DayRoute
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.MuscleAnalysisRoute
import dev.appgym.ui.nav.PlanExerciseRoute
import dev.appgym.ui.nav.StartWorkoutRoute
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private class DayVm(val app: App, id: Long) : ViewModel() {
    val repo = ProgramRepo(app)
    val day = app.db.programs().observeDay(id).state(null)
}

@Composable
internal fun DayScreen(nav: NavController, id: Long) {
    val vm = appViewModel { DayVm(it, id) }
    val full by vm.day.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var deleting by rememberSaveable { mutableStateOf(false) }
    var resting by rememberSaveable { mutableStateOf<Long?>(null) }
    var removing by rememberSaveable { mutableStateOf<Long?>(null) }

    val data = full ?: return Screen("Día", onBack = { nav.popBackStack() }) { Loading() }
    val day = data.day
    val add = { nav.navigate(ExercisePickerRoute(dayId = id)) }

    Screen(
        "",
        onBack = { nav.popBackStack() },
        actions = {
            OverflowMenu(
                listOf(
                    MenuItem("Analizar músculos", Icons.Outlined.Insights) { nav.navigate(MuscleAnalysisRoute(dayId = id)) },
                    MenuItem("Duplicar día", Icons.Outlined.ContentCopy) {
                        scope.launch {
                            vm.repo.duplicateDay(id)?.let { nav.navigate(DayRoute(it)) { popUpTo<DayRoute> { inclusive = true } } }
                        }
                    },
                    MenuItem("Eliminar día", Icons.Outlined.Delete, danger = true) { deleting = true },
                )
            )
        },
    ) { padding ->
        var items by remember { mutableStateOf(data.exercises) }
        LaunchedEffect(data) { items = data.exercises }
        val listState = rememberLazyListState()
        val reorder = rememberReorderableLazyListState(listState) { from, to ->
            val a = items.indexOfFirst { it.plan.id == from.key }
            val b = items.indexOfFirst { it.plan.id == to.key }
            if (a >= 0 && b >= 0) items = items.toMutableList().apply { add(b, removeAt(a)) }
        }
        fun exerciseMenu(row: PlanExerciseFull) = buildList {
            val id = row.plan.id
            val plans = items.map { it.plan }
            fun arrange(ordered: List<PlanExercise>) {
                vm.app.scope.launch { vm.repo.arrange(ordered) }
            }
            add(MenuItem("Resultados anteriores", Icons.Outlined.Insights) { nav.navigate(ExerciseStatsRoute(row.exercise.id)) })
            add(MenuItem("Técnica", Icons.Outlined.Info) { nav.navigate(ExerciseRoute(row.exercise.id)) })
            add(MenuItem("Descansos", Icons.Outlined.Timer) { resting = id })
            // La fila puede seguir aquí un instante después de salir de la lista.
            if (plans.any { it.id == id }) {
                nextToLink(plans, id)?.let { next ->
                    add(MenuItem("Superserie con el siguiente", Icons.Outlined.Link) { arrange(linkPlans(plans, id, next.id)) })
                }
                if (planGroup(plans, id).isNotEmpty()) {
                    add(MenuItem("Deshacer superserie", Icons.Outlined.LinkOff) { arrange(unlinkPlans(plans, id)) })
                }
            }
            add(MenuItem("Quitar del día", Icons.Outlined.Delete, danger = true) { removing = id })
        }
        LazyColumn(state = listState, contentPadding = padding) {
            item { CartelPoster(day.name, posterArt(items), zone = 170.dp, titleHeight = 110.dp) }
            if (items.isEmpty()) item {
                EmptyState(
                    Icons.Outlined.FitnessCenter, "Aún no hay ejercicios",
                    "Añade los ejercicios de este día para poder empezar el entreno.",
                    action = "Añadir ejercicio", onAction = add,
                )
            } else item {
                InkButton(
                    "Empezar", { nav.navigate(StartWorkoutRoute(dayId = id)) },
                    Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 14.dp),
                )
                Rule()
            }
            items(items, key = { it.plan.id }) { row ->
                ReorderableItem(reorder, key = row.plan.id) { dragging ->
                    PlanRow(
                        row,
                        dragging = dragging,
                        inSuperset = row.plan.superset != null && items.count { it.plan.superset == row.plan.superset } > 1,
                        rest = row.plan.rests.work ?: settings.restWorkSec,
                        sides = row.plan.rests.sides ?: settings.restSidesSec,
                        handle = {
                            IconButton(
                                {},
                                Modifier.draggableHandle(onDragStopped = {
                                    val ordered = items.map { it.plan }
                                    vm.app.scope.launch { vm.repo.arrange(ordered) }
                                }),
                            ) { Icon(Icons.Outlined.DragHandle, "Mover ${row.exercise.name}", tint = MaterialTheme.colorScheme.outline) }
                        },
                        menu = { exerciseMenu(row) },
                        onClick = { nav.navigate(PlanExerciseRoute(row.plan.id)) },
                    )
                }
            }
            if (items.isNotEmpty()) item {
                ListRow("Añadir ejercicio", trailing = { Icon(Icons.Outlined.Add, null) }, onClick = add)
            }
            item { DayFields(vm.app, day) }
        }
    }

    data.exercises.find { it.plan.id == resting }?.let { row ->
        RestsDialog(vm.app, row.plan.rests, row.exercise, settings, { resting = null }) {
            val updated = row.plan.copy(rests = it)
            vm.app.scope.launch { vm.app.db.programs().upsertPlan(updated) }
        }
    }
    data.exercises.find { it.plan.id == removing }?.let { row ->
        RemovePlanDialog(row.exercise.name, { removing = null }) { vm.app.scope.launch { vm.repo.remove(row.plan) } }
    }
    if (deleting) DeleteDayDialog({ deleting = false }) {
        vm.app.scope.launch { vm.app.db.programs().deleteDay(day) }
        nav.popBackStack()
    }
}

@Composable
internal fun DeleteDayDialog(onDismiss: () -> Unit, onDelete: () -> Unit) {
    ConfirmDialog("Eliminar día", "Se borrará con sus ejercicios. Los entrenos ya registrados se conservan.", "Eliminar", onDismiss, onDelete)
}

/** El dibujo del primer ejercicio que lo tenga; si ninguno, la primera foto. Como la portada de Inicio. */
@Composable
private fun posterArt(rows: List<PlanExerciseFull>): PosterArt? {
    val art = illustrations()
    val drawn = rows.firstNotNullOfOrNull { row ->
        val key = planKey(row.plan.id)
        if (art.photo(row.exercise, key) != null) null
        else art.resolve(row.exercise.id, row.exercise.catalogKey, key)?.let { row.exercise to it }
    }
    if (drawn == null) {
        return rows.firstNotNullOfOrNull { art.photo(it.exercise, planKey(it.plan.id)) }?.let { PosterArt(photo = it) }
    }
    val (exercise, drawing) = drawn
    return PosterArt(drawing, weightKg = heaviestWeight(exercise.id), barKg = exercise.barKg)
}

/** Nombre y nota, guardados según se escriben. */
@Composable
private fun DayFields(app: App, day: ProgramDay) {
    var name by remember(day.id) { mutableStateOf(day.name) }
    var note by remember(day.id) { mutableStateOf(day.note) }
    fun save() {
        val updated = day.copy(name = name.ifBlank { "Día ${day.position + 1}" }, note = note)
        app.scope.launch { app.db.programs().upsertDay(updated) }
    }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    OutlinedTextField(
        name, { name = it; save() }, Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 24.dp),
        label = { Text("Nombre del día") }, singleLine = true, keyboardOptions = words, colors = appFieldColors(),
    )
    NoteField(note, { note = it; save() }, "Nota del día", Modifier.padding(horizontal = Gutter, vertical = 8.dp))
}

@Composable
private fun PlanRow(
    row: PlanExerciseFull, dragging: Boolean, inSuperset: Boolean, rest: Int, sides: Int, handle: @Composable () -> Unit,
    menu: () -> List<MenuItem>, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val target = row.plan.target
    val detail = listOfNotNull(
        "Sin objetivo".takeIf { target.isBlank() },
        "Descanso ${Fmt.clock(rest.toLong())}",
        "Entre lados ${Fmt.clock(sides.toLong())}".takeIf { row.exercise.unilateral },
        "Superserie".takeIf { inSuperset },
    ).joinToString(" · ")
    ListRow(
        row.exercise.name,
        Modifier.background(if (dragging) scheme.surfaceContainerHigh else scheme.background),
        detail = detail,
        leading = {
            Box {
                ExerciseBadge(row.exercise, entry = planKey(row.plan.id), size = 56.dp)
                if (inSuperset) Box(
                    Modifier.align(Alignment.CenterStart).size(width = 4.dp, height = 56.dp).background(MaterialTheme.gym.ink)
                )
            }
        },
        trailing = {
            if (target.isNotBlank()) Text(
                prettyTarget(target), Modifier.widthIn(max = 96.dp),
                style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            handle()
        },
        menu = menu,
        onClick = onClick,
    )
}
