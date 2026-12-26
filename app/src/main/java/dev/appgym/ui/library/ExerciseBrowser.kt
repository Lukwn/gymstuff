@file:Suppress("DEPRECATION") // BasicTextField por valor: aquí basta y es más simple que TextFieldState

package dev.appgym.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.LocalRailInset
import dev.appgym.ui.components.Seam
import dev.appgym.ui.components.state
import dev.appgym.ui.theme.SlantLeftShape
import dev.appgym.ui.theme.SlantRightShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.overlapSlantStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Lo buscado y lo que ha salido, juntos para saber cuándo volver arriba. */
internal data class Criteria(val query: String, val filters: Filters)

internal class Results(val criteria: Criteria, val items: List<Exercise>, val groups: List<MuscleGroup>?)

internal class BrowserVm(val app: App) : ViewModel() {
    var query by mutableStateOf("")
    var filters by mutableStateOf(Filters())

    /** Grupos desplegados, en el orden en que se abrieron. */
    var open by mutableStateOf(emptySet<Muscle>())

    /** Músculo que se está mirando, para proponerlo al crear un ejercicio. */
    val muscle get() = filters.muscle ?: open.lastOrNull().takeIf { isGrouped(query, filters) }

    fun backToGroups() {
        query = ""
        filters = filters.copy(scope = null, muscle = null)
    }

    private val dao = app.db.exercises()
    private val all = dao.all().map(::index).flowOn(Dispatchers.Default)

    val results = combine(all, dao.recentIds(), snapshotFlow { Criteria(query, filters) }) { list, recent, criteria ->
        val found = search(list, recent, criteria.query, criteria.filters)
        Results(criteria, found, if (isGrouped(criteria.query, criteria.filters)) groups(found, recent) else null)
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
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val rail = LocalRailInset.current
    val filters = vm.filters
    val hasFilters = filters.muscle != null || filters.equipment != null || filters.category != null || filters.scope != null
    var showFilters by rememberSaveable { mutableStateOf(false) }

    val filtering = showFilters || hasFilters

    BackHandler(vm.query.isNotEmpty() || filters.scope != null || filters.muscle != null) { vm.backToGroups() }

    Column(Modifier.fillMaxSize().padding(padding)) {
        Row(Modifier.fillMaxWidth().height(52.dp)) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(SlantRightShape())
                    .background(colors.surfaceContainerLow)
                    .padding(start = Gutter, end = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                BasicTextField(
                    value = vm.query,
                    onValueChange = { vm.query = it },
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Buscar ejercicio" },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    singleLine = true,
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    decorationBox = { inner ->
                        Box {
                            if (vm.query.isEmpty()) {
                                val count = results?.items?.size
                                Text(
                                    if (count != null && !hasFilters) "$count ejercicios" else "Buscar ejercicio",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
                if (vm.query.isNotEmpty()) {
                    IconButton({ vm.query = "" }, Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Close, "Borrar búsqueda", Modifier.size(18.dp))
                    }
                }
            }
            Box(
                Modifier
                    .width(60.dp)
                    .fillMaxHeight()
                    .overlapSlantStart(8.dp)
                    .clip(SlantLeftShape())
                    .background(if (filtering) gym.obi else colors.surfaceContainerHigh)
                    .clickable(role = Role.Button) { showFilters = !showFilters }
                    .padding(start = 6.dp)
                    .semantics { contentDescription = "Filtros" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Tune,
                    null,
                    Modifier.size(20.dp),
                    tint = if (filtering) gym.onObi else colors.onSurface,
                )
            }
        }

        if (filtering) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = Gutter, end = Gutter + rail, top = 6.dp),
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
        }

        val found = results ?: return@Column Loading()
        // La lista de grupos conserva su sitio mientras se busca.
        val groupState = rememberSaveable(found.criteria.filters.equipment, found.criteria.filters.category, saver = LazyListState.Saver) {
            LazyListState()
        }
        if (!found.groups.isNullOrEmpty()) {
            GroupedList(vm, found.groups, groupState, showShortcuts = !filtering, bottomSpace, isSelected, trailing, onClick)
            return@Column
        }
        // Cada búsqueda empieza arriba; al volver de un detalle se conserva la posición.
        val listState = rememberSaveable(found.criteria, saver = LazyListState.Saver) { LazyListState() }
        LazyColumn(
            Modifier.fillMaxSize().padding(top = Seam),
            state = listState,
            contentPadding = bottomSpace,
            verticalArrangement = Arrangement.spacedBy(Seam),
        ) {
            if (found.items.isEmpty()) item { NoResults(found.criteria, onCreate) }
            items(found.items, key = { it.id }, contentType = { "exercise" }) { exercise ->
                ExerciseRow(exercise, "${exercise.muscle.label} · ${exercise.equipment.label}", isSelected, trailing, onClick)
            }
        }
    }
}

@Composable
internal fun ExerciseRow(
    exercise: Exercise,
    detail: String,
    isSelected: ((Exercise) -> Boolean)?,
    trailing: @Composable RowScope.(Exercise) -> Unit,
    onClick: (Exercise) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val selected = isSelected?.invoke(exercise)
    ListRow(
        exercise.name,
        modifier = modifier
            .background(if (selected == true) colors.surfaceContainerHigh else colors.surfaceContainerLow)
            .then(if (selected == null) Modifier else Modifier.semantics { this.selected = selected }),
        detail = detail,
        leading = { ExerciseBadge(exercise) },
        trailing = { trailing(exercise) },
        onClick = { onClick(exercise) },
    )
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
            shape = MaterialTheme.shapes.small,
            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null) },
        )
        OptionMenu(open, { open = false }, options, label, onPick, none = "Cualquiera")
    }
}
