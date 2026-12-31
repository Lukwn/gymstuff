package dev.appgym.ui.programs

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.DayFull
import dev.appgym.data.db.ProgramDay
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.domain.Calc
import dev.appgym.domain.planKey
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.home.seriesText
import dev.appgym.ui.nav.DayRoute
import dev.appgym.ui.nav.MuscleAnalysisRoute
import dev.appgym.ui.nav.ProgramEditRoute
import dev.appgym.ui.nav.ProgramRoute
import dev.appgym.ui.nav.StartWorkoutRoute
import dev.appgym.ui.settings.ShareRequest
import dev.appgym.ui.settings.share
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private class ProgramVm(val app: App, id: Long) : ViewModel() {
    val repo = ProgramRepo(app)
    val program = app.db.programs().observe(id).state(null)
}

@Composable
internal fun ProgramScreen(nav: NavController, id: Long) {
    val vm = appViewModel { ProgramVm(it, id) }
    val full by vm.program.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var addingDay by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var deletingDay by remember { mutableStateOf<ProgramDay?>(null) }
    val share = rememberShareProgram(vm.repo)

    val data = full ?: return Screen("Rutina", onBack = { nav.popBackStack() }) { Loading() }
    val program = data.program

    Screen(
        "Rutina",
        onBack = { nav.popBackStack() },
        actions = {
            OverflowMenu(
                listOf(
                    MenuItem("Editar", Icons.Outlined.Edit) { nav.navigate(ProgramEditRoute(id)) },
                    MenuItem("Duplicar", Icons.Outlined.ContentCopy) {
                        scope.launch {
                            vm.repo.duplicate(id)?.let { nav.navigate(ProgramRoute(it)) { popUpTo<ProgramRoute> { inclusive = true } } }
                        }
                    },
                    MenuItem("Eliminar rutina", Icons.Outlined.Delete, danger = true) { deleting = true },
                )
            )
        },
    ) { padding ->
        var items by remember { mutableStateOf(data.days) }
        LaunchedEffect(data) { items = data.days }
        val listState = rememberLazyListState()
        val reorder = rememberReorderableLazyListState(listState) { from, to ->
            val a = items.indexOfFirst { it.day.id == from.key }
            val b = items.indexOfFirst { it.day.id == to.key }
            if (a >= 0 && b >= 0) items = items.toMutableList().apply { add(b, removeAt(a)) }
        }
        fun dayMenu(day: DayFull) = buildList {
            val dayId = day.day.id
            if (day.exercises.isNotEmpty()) add(MenuItem("Empezar", Icons.Outlined.PlayArrow) { nav.navigate(StartWorkoutRoute(dayId = dayId)) })
            add(MenuItem("Analizar músculos", Icons.Outlined.Insights) { nav.navigate(MuscleAnalysisRoute(dayId = dayId)) })
            add(MenuItem("Duplicar día", Icons.Outlined.ContentCopy) { vm.app.scope.launch { vm.repo.duplicateDay(dayId) } })
            add(MenuItem("Eliminar día", Icons.Outlined.Delete, danger = true) { deletingDay = day.day })
        }
        LazyColumn(state = listState, contentPadding = padding) {
            item {
                Column(Modifier.padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 16.dp)) {
                    BigTitle(program.name, maxHeight = 110.dp)
                    Text(
                        "${program.goal.label} · ${days(data.days.size)}",
                        Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (program.description.isNotBlank()) Text(
                        program.description,
                        Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Rule()
            }
            if (items.isEmpty()) item {
                EmptyState(
                    Icons.AutoMirrored.Outlined.EventNote, "Aún no hay días",
                    "Añade un día por cada sesión distinta de la semana.",
                    action = "Añadir día", onAction = { addingDay = true },
                )
            }
            items(items, key = { it.day.id }) { day ->
                ReorderableItem(reorder, key = day.day.id) { dragging ->
                    DayRow(
                        day,
                        dragging = dragging,
                        handle = {
                            IconButton(
                                {},
                                Modifier.draggableHandle(onDragStopped = {
                                    val ordered = items.mapIndexed { i, d -> d.day.copy(position = i) }
                                    vm.app.scope.launch { vm.app.db.programs().updateDays(ordered) }
                                }),
                            ) { Icon(Icons.Outlined.DragHandle, "Mover ${day.day.name}", tint = MaterialTheme.colorScheme.outline) }
                        },
                        menu = { dayMenu(day) },
                        onClick = { nav.navigate(DayRoute(day.day.id)) },
                    )
                }
            }
            // Sin días, el botón de añadir ya lo lleva el estado vacío.
            if (items.isNotEmpty()) item {
                ListRow("Añadir día", trailing = { Icon(Icons.Outlined.Add, null) }) { addingDay = true }
            }
            item {
                ListRow(
                    "Analizar músculos",
                    detail = "Series previstas por grupo",
                    trailing = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
                ) { nav.navigate(MuscleAnalysisRoute(programId = id)) }
            }
            item {
                ListRow(
                    "Compartir",
                    detail = "Fichero JSON",
                    trailing = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
                    onClick = { share(id) },
                )
            }
        }
    }

    if (addingDay) NameDialog("Nuevo día", "Día ${data.days.size + 1}", "Añadir", { addingDay = false }) { name ->
        scope.launch { nav.navigate(DayRoute(vm.repo.addDay(id, name))) }
    }
    deletingDay?.let { day ->
        DeleteDayDialog({ deletingDay = null }) { vm.app.scope.launch { vm.app.db.programs().deleteDay(day) } }
    }
    if (deleting) DeleteProgramDialog({ deleting = false }) {
        vm.app.scope.launch { vm.app.db.programs().delete(program) }
        nav.popBackStack()
    }
}

@Composable
internal fun DeleteProgramDialog(onDismiss: () -> Unit, onDelete: () -> Unit) {
    ConfirmDialog("Eliminar rutina", "Se borrarán sus días. Los entrenos ya registrados se conservan.", "Eliminar", onDismiss, onDelete)
}

/** Exporta una rutina y la ofrece a otras apps; si falla, lo dice en un diálogo. */
@Composable
internal fun rememberShareProgram(repo: ProgramRepo): (Long) -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    error?.let { message ->
        AppDialog(
            onDismissRequest = { error = null },
            title = "No se puede compartir",
            text = { Text(message) },
            confirmButton = { TextButton({ error = null }) { Text("Entendido") } },
        )
    }

    return { id ->
        scope.launch {
            try {
                val file = repo.export(id)
                if (file == null) error = "No se ha podido crear el fichero."
                else if (!context.share(ShareRequest(file, "application/json"))) {
                    error = "No hay ninguna app que acepte este fichero."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ProgramScreen", "No se pudo exportar la rutina", e)
                error = "No se ha podido crear el fichero."
            }
        }
    }
}

/** Un día: el dibujo de su primer ejercicio, lo que lleva y las series previstas si todos los objetivos las dicen. */
@Composable
private fun DayRow(
    day: DayFull, dragging: Boolean, handle: @Composable () -> Unit, menu: () -> List<MenuItem>, onClick: () -> Unit,
) {
    val exercises = day.exercises
    val counts = exercises.map { Calc.targetSets(it.plan.target) }
    val sets = if (counts.isEmpty() || null in counts) null else counts.filterNotNull().sum()
    val scheme = MaterialTheme.colorScheme
    ListRow(
        day.day.name,
        Modifier.background(if (dragging) scheme.surfaceContainerHigh else scheme.background),
        detail = if (exercises.isEmpty()) "Sin ejercicios" else exercises.joinToString(", ") { it.exercise.name },
        leading = exercises.firstOrNull()?.let { first ->
            {
                // Los nombres ya van en el texto: el dibujo no se vuelve a leer.
                Box(Modifier.clearAndSetSemantics {}) { ExerciseBadge(first.exercise, entry = planKey(first.plan.id), size = 56.dp) }
            }
        },
        trailing = {
            if (sets != null) Text(
                "$sets",
                Modifier.semantics { contentDescription = seriesText(sets) },
                style = MaterialTheme.typography.headlineSmall,
            )
            handle()
        },
        menu = menu,
        onClick = onClick,
    )
}
