package dev.appgym.ui.programs

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.ProgramFull
import dev.appgym.data.repo.ImportedRoutines
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.data.repo.UserError
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ProgramEditRoute
import dev.appgym.ui.nav.ProgramRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private class ProgramsVm(val app: App) : ViewModel() {
    val repo = ProgramRepo(app)
    val programs = app.db.programs().all().state(null)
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
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::import) }

    Screen(
        "Rutinas",
        actions = {
            OverflowMenu(listOf(MenuItem("Importar rutina", Icons.Outlined.FileDownload) { open.launch(arrayOf("*/*")) }))
        },
        fab = {
            ExtendedFloatingActionButton(
                text = { Text("Nueva rutina") },
                icon = { Icon(Icons.Outlined.Add, "Nueva rutina") },
                onClick = { nav.navigate(ProgramEditRoute()) },
            )
        },
    ) { padding ->
        val list = programs ?: return@Screen Loading()
        var items by remember { mutableStateOf(list) }
        LaunchedEffect(list) { items = list }
        val listState = rememberLazyListState()
        val reorder = rememberReorderableLazyListState(listState) { from, to ->
            val a = items.indexOfFirst { it.program.id == from.key }
            val b = items.indexOfFirst { it.program.id == to.key }
            if (a >= 0 && b >= 0) items = items.toMutableList().apply { add(b, removeAt(a)) }
        }
        LazyColumn(state = listState, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (items.isEmpty()) item {
                EmptyState(Icons.Outlined.ViewAgenda, "Aún no tienes rutinas", "Crea la tuya, importa un fichero o parte de una plantilla.")
            }
            items(items, key = { it.program.id }) { program ->
                ReorderableItem(reorder, key = program.program.id) { dragging ->
                    ProgramCard(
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
                        onClick = { nav.navigate(ProgramRoute(program.program.id)) },
                    )
                }
            }
            if (templates.isNotEmpty()) {
                item { SectionTitle("Plantillas") }
                item {
                    Panel(padding = PaddingValues(0.dp)) {
                        templates.forEach { template ->
                            ListRow(
                                template.name,
                                detail = "${days(template.days.size)} · ${template.description}",
                                trailing = { Icon(Icons.Outlined.Add, "Añadir a mis rutinas", tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    if (!adding) {
                                        adding = true
                                        scope.launch {
                                            val id = vm.repo.add(template)
                                            adding = false
                                            nav.navigate(ProgramRoute(id))
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = if (text.isEmpty()) null else ({ Text(text, Modifier.verticalScroll(rememberScrollState())) }),
        confirmButton = { TextButton(onDismiss) { Text("Entendido") } },
    )
}

internal fun days(count: Int) = if (count == 1) "1 día" else "$count días"

@Composable
private fun ProgramCard(program: ProgramFull, dragging: Boolean, handle: @Composable () -> Unit, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Panel(
        color = if (dragging) scheme.surfaceContainerHigh else scheme.surfaceContainerLow,
        onClick = onClick,
        padding = PaddingValues(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(program.program.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            handle()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tag(program.program.goal.label, scheme.primary)
            Tag(days(program.days.size))
        }
        if (program.days.isNotEmpty()) Text(
            program.days.joinToString(" · ") { it.day.name },
            Modifier.padding(top = 8.dp, end = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
