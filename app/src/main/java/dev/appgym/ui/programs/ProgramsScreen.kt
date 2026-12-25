package dev.appgym.ui.programs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.ProgramFull
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ProgramEditRoute
import dev.appgym.ui.nav.ProgramRoute
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private class ProgramsVm(val app: App) : ViewModel() {
    val repo = ProgramRepo(app)
    val programs = app.db.programs().all().state(null)
    val templates = flow { emit(repo.templates()) }.state(emptyList())
}

@Composable
internal fun ProgramsScreen(nav: NavController) {
    val vm = appViewModel { ProgramsVm(it) }
    val programs by vm.programs.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }

    Screen(
        "Rutinas",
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
                EmptyState(Icons.Outlined.ViewAgenda, "Aún no tienes rutinas", "Crea la tuya o parte de una plantilla.")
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
