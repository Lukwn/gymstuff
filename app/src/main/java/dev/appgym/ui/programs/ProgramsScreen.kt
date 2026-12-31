package dev.appgym.ui.programs

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewAgenda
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Program
import dev.appgym.data.db.ProgramFull
import dev.appgym.data.repo.ImportedRoutines
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.data.repo.UserError
import dev.appgym.domain.DoneRef
import dev.appgym.domain.Fmt
import dev.appgym.domain.PlanRef
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.suggestedDay
import dev.appgym.ui.components.AccentZone
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.ContextMenu
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.OneLine
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.menuClickable
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ProgramEditRoute
import dev.appgym.ui.nav.ProgramRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private class ProgramsVm(val app: App) : ViewModel() {
    val repo = ProgramRepo(app)
    /** Las rutinas y el día que toca, que marca la rutina en uso; sin ningún entreno de ellas no hay ninguna. */
    val programs = combine(app.db.programs().all(), app.db.workouts().headers()) { programs, workouts ->
        val plans = programs.map { p -> PlanRef(p.program.id, p.days.map { it.day.id }) }
        val done = workouts.filter { it.status == WorkoutStatus.DONE }.map { DoneRef(it.programId, it.dayId) }
        val used = done.any { d -> plans.any { it.programId == d.programId && d.dayId in it.dayIds } }
        programs to if (used) suggestedDay(plans, done) else null
    }.state(null)
    val templates = flow { emit(repo.templates()) }.state(emptyList())

    var imported by mutableStateOf<ImportedRoutines?>(null)
    var importError by mutableStateOf<String?>(null)
    private var importing = false

    fun import(uri: Uri) {
        if (importing) return
        importing = true
        viewModelScope.launch {
            try {
                imported = repo.import(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UserError) {
                importError = e.message
            } catch (e: Exception) {
                Log.w("ProgramsVm", "No se pudo importar la rutina", e)
                importError = "Algo ha fallado al importar la rutina."
            } finally {
                importing = false
            }
        }
    }
}

@Composable
internal fun ProgramsScreen(nav: NavController) {
    val vm = appViewModel { ProgramsVm(it) }
    val programs by vm.programs.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Program?>(null) }
    val share = rememberShareProgram(vm.repo)

    fun programMenu(program: Program) = listOf(
        MenuItem("Editar", Icons.Outlined.Edit) { nav.navigate(ProgramEditRoute(program.id)) },
        MenuItem("Duplicar", Icons.Outlined.ContentCopy) { vm.app.scope.launch { vm.repo.duplicate(program.id) } },
        MenuItem("Compartir", Icons.Outlined.Share) { share(program.id) },
        MenuItem("Eliminar rutina", Icons.Outlined.Delete, danger = true) { deleting = program },
    )
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::import) }

    Screen("Rutinas") { padding ->
        val (list, nextDay) = programs ?: return@Screen Loading()
        var items by remember { mutableStateOf(list) }
        LaunchedEffect(list) { items = list }
        val listState = rememberLazyListState()
        val reorder = rememberReorderableLazyListState(listState) { from, to ->
            val a = items.indexOfFirst { it.program.id == from.key }
            val b = items.indexOfFirst { it.program.id == to.key }
            if (a >= 0 && b >= 0) items = items.toMutableList().apply { add(b, removeAt(a)) }
        }
        val current = items.firstOrNull { p -> p.days.any { it.day.id == nextDay } }
        LazyColumn(state = listState, contentPadding = padding) {
            if (items.isEmpty()) item {
                EmptyState(Icons.Outlined.ViewAgenda, "Aún no tienes rutinas", "Crea la tuya, importa un fichero o parte de una plantilla.")
            }
            if (current != null) item(key = "current") {
                CurrentProgram(current, nextDay, { programMenu(current.program) }) { nav.navigate(ProgramRoute(current.program.id)) }
            }
            items(items.filter { it.program.id != current?.program?.id }, key = { it.program.id }) { program ->
                ReorderableItem(reorder, key = program.program.id) { dragging ->
                    ProgramRow(
                        program,
                        dragging = dragging,
                        handle = {
                            IconButton(
                                {},
                                Modifier.draggableHandle(onDragStopped = {
                                    val ordered = items.mapIndexed { i, p -> p.program.copy(position = i) }
                                    vm.app.scope.launch { vm.app.db.programs().updatePrograms(ordered) }
                                }),
                            ) { Icon(Icons.Outlined.DragHandle, "Mover ${program.program.name}", tint = MaterialTheme.colorScheme.outline) }
                        },
                        menu = { programMenu(program.program) },
                        onClick = { nav.navigate(ProgramRoute(program.program.id)) },
                    )
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GhostButton("Importar", { open.launch(arrayOf("*/*")) }, Modifier.weight(1f), small = true)
                    InkButton("Nueva", { nav.navigate(ProgramEditRoute()) }, Modifier.weight(1f), small = true)
                }
            }
            if (templates.isNotEmpty()) {
                item { SectionTitle("Plantillas") }
                items(templates) { template ->
                    ListRow(
                        template.name,
                        detail = "${days(template.days.size)} · ${template.description}",
                        trailing = { Icon(Icons.Outlined.Add, "Añadir a mis rutinas") },
                    ) {
                        if (!adding) {
                            adding = true
                            scope.launch {
                                val id = vm.repo.add(template)
                                adding = false
                                nav.navigate(ProgramRoute(id))
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    deleting?.let { program ->
        DeleteProgramDialog({ deleting = null }) { vm.app.scope.launch { vm.app.db.programs().delete(program) } }
    }
    vm.imported?.let { result ->
        val single = result.ids.singleOrNull()
        val close = {
            vm.imported = null
            if (single != null) nav.navigate(ProgramRoute(single))
        }
        val notes = listOfNotNull(
            result.created.takeIf { it.isNotEmpty() }?.let { "Ejercicios nuevos: ${it.joinToString(", ")}." },
            result.skipped.takeIf { it.isNotEmpty() }?.let { "Sin reconocer, no se han añadido: ${it.joinToString(", ")}." },
        )
        if (single != null && notes.isEmpty()) LaunchedEffect(result) { close() }
        else ImportDialog(
            if (result.ids.size == 1) "Rutina importada" else "Rutinas importadas",
            notes.joinToString("\n\n"),
            close,
        )
    }
    vm.importError?.let { ImportDialog("No se pudo importar", it) { vm.importError = null } }
}

@Composable
private fun ImportDialog(title: String, text: String, onDismiss: () -> Unit) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = if (text.isEmpty()) null else ({ Text(text, Modifier.verticalScroll(rememberScrollState())) }),
        confirmButton = { TextButton(onDismiss) { Text("Entendido") } },
    )
}

internal fun days(count: Int) = if (count == 1) "1 día" else "$count días"

/** La rutina en uso: la única zona de acento de la pantalla. */
@Composable
private fun CurrentProgram(program: ProgramFull, nextDay: Long?, menu: () -> List<MenuItem>, onClick: () -> Unit) {
    ContextMenu(menu) { onLongClick ->
        AccentZone(Modifier.menuClickable(onLongClick, role = Role.Button, onClick = onClick)) {
            Text("En uso", style = MaterialTheme.typography.titleSmall)
            OneLine(
                program.program.name.uppercase(Fmt.locale), MaterialTheme.typography.displaySmall,
                Modifier.padding(vertical = 8.dp), min = 20,
            )
            Text(
                program.days.joinToString(" · ") { if (it.day.id == nextDay) "${it.day.name}, la siguiente" else it.day.name },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProgramRow(
    program: ProgramFull, dragging: Boolean, handle: @Composable () -> Unit, menu: () -> List<MenuItem>, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ListRow(
        program.program.name,
        Modifier.background(if (dragging) scheme.surfaceContainerHigh else scheme.background),
        detail = "${days(program.days.size)} · ${program.program.goal.label}",
        trailing = {
            handle()
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null)
        },
        menu = menu,
        onClick = onClick,
    )
}
