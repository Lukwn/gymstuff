package dev.appgym.ui.programs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.PlanExerciseFull
import dev.appgym.data.db.ProgramDay
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.domain.Fmt
import dev.appgym.domain.planKey
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.DayRoute
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.nav.MuscleAnalysisRoute
import dev.appgym.ui.nav.PlanExerciseRoute
import dev.appgym.ui.nav.StartWorkoutRoute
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

    val data = full ?: return Screen("Día", onBack = { nav.popBackStack() }) { Loading() }
    val day = data.day
    val add = { nav.navigate(ExercisePickerRoute(dayId = id)) }

    Screen(
        day.name,
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(add) { Icon(Icons.Outlined.Add, "Añadir ejercicio") }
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
        bottomBar = {
            Button(
                { nav.navigate(StartWorkoutRoute(dayId = id)) },
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
                enabled = data.exercises.isNotEmpty(),
            ) { Text("Empezar entreno") }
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
        LazyColumn(state = listState, contentPadding = padding) {
            item { DayHeader(vm.app, day) }
            if (items.isEmpty()) item {
                EmptyState(
                    Icons.Outlined.FitnessCenter, "Aún no hay ejercicios",
                    "Añade los ejercicios de este día para poder empezar el entreno.",
                    action = "Añadir ejercicio", onAction = add,
                )
            } else item { SectionTitle("Ejercicios", action = "Añadir", onAction = add) }
            items(items, key = { it.plan.id }) { row ->
                ReorderableItem(reorder, key = row.plan.id) { dragging ->
                    Surface(
                        color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        PlanRow(
                            row,
                            inSuperset = row.plan.superset != null && items.count { it.plan.superset == row.plan.superset } > 1,
                            rest = row.plan.rests.work ?: settings.restWorkSec,
                            handle = {
                                IconButton(
                                    {},
                                    Modifier.draggableHandle(onDragStopped = {
                                        val ordered = items.map { it.plan }
                                        vm.app.scope.launch { vm.repo.arrange(ordered) }
                                    }),
                                ) { Icon(Icons.Outlined.DragHandle, "Mover ${row.exercise.name}", tint = MaterialTheme.colorScheme.outline) }
                            },
                            onClick = { nav.navigate(PlanExerciseRoute(row.plan.id)) },
                        )
                    }
                }
            }
        }
    }

    if (deleting) ConfirmDialog(
        "Eliminar día", "Se borrará con sus ejercicios. Los entrenos ya registrados se conservan.", "Eliminar", { deleting = false },
    ) {
        vm.app.scope.launch { vm.app.db.programs().deleteDay(day) }
        nav.popBackStack()
    }
}

/** Nombre y nota, guardados según se escriben. */
@Composable
private fun DayHeader(app: App, day: ProgramDay) {
    var name by remember(day.id) { mutableStateOf(day.name) }
    var note by remember(day.id) { mutableStateOf(day.note) }
    fun save() {
        val updated = day.copy(name = name.ifBlank { "Día ${day.position + 1}" }, note = note)
        app.scope.launch { app.db.programs().upsertDay(updated) }
    }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    OutlinedTextField(
        name, { name = it; save() }, Modifier.fillMaxWidth().padding(horizontal = Gutter),
        label = { Text("Nombre del día") }, singleLine = true, keyboardOptions = words,
    )
    NoteField(note, { note = it; save() }, "Nota del día", Modifier.padding(horizontal = Gutter, vertical = 8.dp))
}

@Composable
private fun PlanRow(row: PlanExerciseFull, inSuperset: Boolean, rest: Int, handle: @Composable () -> Unit, onClick: () -> Unit) {
    val detail = listOfNotNull(
        row.plan.target.ifBlank { "Sin objetivo" },
        "Descanso ${Fmt.clock(rest.toLong())}",
        "Superserie".takeIf { inSuperset },
    ).joinToString(" · ")
    ListRow(
        row.exercise.name,
        detail = detail,
        leading = {
            Box {
                ExerciseBadge(row.exercise, entry = planKey(row.plan.id))
                if (inSuperset) Box(
                    Modifier.align(Alignment.CenterStart).size(width = 4.dp, height = 48.dp).background(MaterialTheme.colorScheme.tertiary)
                )
            }
        },
        trailing = { handle() },
        onClick = onClick,
    )
}
