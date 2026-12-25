package dev.appgym.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.Muscle
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MuscleBadge
import dev.appgym.ui.components.state
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Lo buscado y lo que ha salido, juntos para saber cuándo volver arriba. */
internal data class Criteria(val query: String, val filters: Filters)

internal class Results(val criteria: Criteria, val items: List<Exercise>)

internal class BrowserVm(val app: App) : ViewModel() {
    var query by mutableStateOf("")
    var filters by mutableStateOf(Filters())

    private val dao = app.db.exercises()
    private val all = dao.all().map(::index).flowOn(Dispatchers.Default)

    val results = combine(all, dao.recentIds(), snapshotFlow { Criteria(query, filters) }) { list, recent, criteria ->
        Results(criteria, search(list, recent, criteria.query, criteria.filters))
    }.flowOn(Dispatchers.Default).state(null)
}

/** Buscador, filtros y lista de ejercicios; lo comparten la biblioteca y la selección. */
@Composable
internal fun ExerciseBrowser(
    vm: BrowserVm,
    padding: PaddingValues,
    onClick: (Exercise) -> Unit,
    onCreate: (String) -> Unit,
    trailing: @Composable RowScope.(Exercise) -> Unit,
    bottomSpace: PaddingValues = PaddingValues(0.dp),
    isSelected: ((Exercise) -> Boolean)? = null,
) {
    val results by vm.results.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    Column(Modifier.fillMaxSize().padding(padding)) {
        OutlinedTextField(
            vm.query,
            { vm.query = it },
            Modifier.fillMaxWidth().padding(horizontal = Gutter),
            placeholder = { Text("Buscar ejercicio") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = if (vm.query.isEmpty()) null else {
                { IconButton({ vm.query = "" }) { Icon(Icons.Outlined.Close, "Borrar búsqueda") } }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            shape = MaterialTheme.shapes.large,
        )
        val filters = vm.filters
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MenuChip("Músculo", filters.muscle, Muscle.entries, { it.label }) { vm.filters = filters.copy(muscle = it) }
            MenuChip("Equipo", filters.equipment, Equipment.entries, { it.label }) { vm.filters = filters.copy(equipment = it) }
            MenuChip("Categoría", filters.category, Category.entries, { it.label }) { vm.filters = filters.copy(category = it) }
        }
        ChipRow(
            ListScope.entries,
            { it == filters.scope },
            { it.label },
            { vm.filters = filters.copy(scope = it.takeIf { _ -> it != filters.scope }) },
        )

        val found = results ?: return@Column Loading()
        // Cada búsqueda empieza arriba; al volver de un detalle se conserva la posición.
        val listState = rememberSaveable(found.criteria, saver = LazyListState.Saver) { LazyListState() }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = bottomSpace) {
            if (found.items.isEmpty()) item { NoResults(found.criteria, onCreate) }
            items(found.items, key = { it.id }, contentType = { "exercise" }) { exercise ->
                val selected = isSelected?.invoke(exercise)
                ListRow(
                    exercise.name,
                    modifier = Modifier
                        .background(if (selected == true) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .then(if (selected == null) Modifier else Modifier.semantics { this.selected = selected }),
                    detail = "${exercise.muscle.label} · ${exercise.equipment.label}",
                    leading = { MuscleBadge(exercise.muscle) },
                    trailing = { trailing(exercise) },
                    onClick = { onClick(exercise) },
                )
            }
        }
    }
}

@Composable
private fun NoResults(criteria: Criteria, onCreate: (String) -> Unit) {
    val name = criteria.query.trim()
    val text = when {
        name.isNotEmpty() -> "Prueba con otras palabras o quita algún filtro."
        criteria.filters.scope == ListScope.FAVORITES -> "Marca ejercicios con la estrella para tenerlos a mano."
        criteria.filters.scope == ListScope.RECENT -> "Aquí saldrán los ejercicios que uses en tus entrenos."
        criteria.filters.scope == ListScope.MINE -> "Crea los ejercicios que no encuentres en el catálogo."
        criteria.filters.scope == ListScope.ARCHIVED -> "Archiva un ejercicio para ocultarlo sin perder su historial."
        else -> "Quita algún filtro para ver más ejercicios."
    }
    EmptyState(
        Icons.Outlined.SearchOff, "Sin resultados", text,
        action = if (name.isEmpty()) null else "Crear «$name»", onAction = { onCreate(name) },
    )
}

@Composable
private fun <T> MenuChip(title: String, value: T?, options: List<T>, label: (T) -> String, onPick: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            value != null,
            { open = true },
            { Text(value?.let(label) ?: title) },
            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null) },
        )
        OptionMenu(open, { open = false }, options, label, onPick, none = "Cualquiera")
    }
}
