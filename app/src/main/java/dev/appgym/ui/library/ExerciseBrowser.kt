@file:Suppress("DEPRECATION") // BasicTextField por valor: aquí basta y es más simple que TextFieldState

package dev.appgym.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SearchOff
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.App
import dev.appgym.app
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import dev.appgym.ui.components.AppChip
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.heaviestWeight
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.state
import dev.appgym.ui.theme.gym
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
    menu: ((Exercise) -> List<MenuItem>)? = null,
) {
    val results by vm.results.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val filters = vm.filters
    val hasFilters = filters.muscle != null || filters.equipment != null || filters.category != null || filters.scope != null
    var showFilters by rememberSaveable { mutableStateOf(false) }

    // Favoritos y recientes ya se ven en su botón: no hace falta abrir el panel por ellos.
    val filtering = showFilters || filters.muscle != null || filters.equipment != null || filters.category != null ||
        filters.scope == ListScope.MINE || filters.scope == ListScope.ARCHIVED

    BackHandler(vm.query.isNotEmpty() || filters.scope != null || filters.muscle != null) { vm.backToGroups() }

    Column(Modifier.fillMaxSize().padding(padding)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Gutter).border(2.dp, gym.ink).heightIn(min = 48.dp).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = vm.query,
                onValueChange = { vm.query = it },
                modifier = Modifier.weight(1f).padding(vertical = 12.dp).semantics { contentDescription = "Buscar ejercicio" },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                singleLine = true,
                cursorBrush = SolidColor(gym.ink),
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
                IconButton({ vm.query = "" }) {
                    Icon(Icons.Outlined.Close, "Borrar búsqueda", Modifier.size(20.dp))
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().ruleBottom(colors.outlineVariant).padding(horizontal = Gutter, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val segment = Modifier.weight(1f)
            Segment("Todos", filters.scope == null, segment) { vm.filters = filters.copy(scope = null) }
            listOf(ListScope.RECENT, ListScope.FAVORITES).forEach { scope ->
                Segment(scope.label, filters.scope == scope, segment) { vm.filters = filters.copy(scope = scope.takeIf { it != filters.scope }) }
            }
            Segment("Filtros", filtering, segment) { showFilters = !showFilters }
        }

        if (filtering) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = Gutter, end = Gutter, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MenuChip("Músculo", filters.muscle, Muscle.entries, { it.label }) { vm.filters = filters.copy(muscle = it) }
                MenuChip("Equipo", filters.equipment, Equipment.entries, { it.label }) { vm.filters = filters.copy(equipment = it) }
                MenuChip("Categoría", filters.category, Category.entries, { it.label }) { vm.filters = filters.copy(category = it) }
            }
            ChipRow(
                listOf(ListScope.MINE, ListScope.ARCHIVED),
                { it == filters.scope },
                { it.label },
                { vm.filters = filters.copy(scope = it.takeIf { _ -> it != filters.scope }) },
                Modifier.ruleBottom(colors.outlineVariant).padding(bottom = 4.dp),
            )
        }

        val found = results ?: return@Column Loading()
        // La lista de grupos conserva su sitio mientras se busca.
        val groupState = rememberSaveable(found.criteria.filters.equipment, found.criteria.filters.category, saver = LazyListState.Saver) {
            LazyListState()
        }
        if (!found.groups.isNullOrEmpty()) {
            GroupedList(vm, found.groups, groupState, bottomSpace, isSelected, trailing, onClick, menu)
            return@Column
        }
        // Cada búsqueda empieza arriba; al volver de un detalle se conserva la posición.
        val listState = rememberSaveable(found.criteria, saver = LazyListState.Saver) { LazyListState() }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = bottomSpace) {
            if (found.items.isEmpty()) item { NoResults(found.criteria, onCreate) }
            items(found.items, key = { it.id }, contentType = { "exercise" }) { exercise ->
                ExerciseRow(exercise, "${exercise.muscle.label} · ${exercise.equipment.label}", isSelected, trailing, onClick, menu = menu)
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
    menu: ((Exercise) -> List<MenuItem>)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val selected = isSelected?.invoke(exercise)
    val context = LocalContext.current
    val settings by context.app.settings.state.collectAsStateWithLifecycle()
    // Sale del mapa que ya usan las insignias: no hay consulta por fila.
    val heaviest = heaviestWeight(exercise.id).takeIf { exercise.tracks.weight }
    ListRow(
        exercise.name,
        modifier = modifier
            .background(if (selected == true) colors.surfaceContainerHigh else colors.background)
            .then(if (selected == null) Modifier else Modifier.semantics { this.selected = selected }),
        detail = detail,
        leading = { ExerciseBadge(exercise, size = 52.dp) },
        trailing = {
            if (heaviest != null) {
                val unit = settings.weightUnit
                val spoken = "Peso máximo ${Fmt.weight(heaviest, unit)}"
                Text(
                    Fmt.weight(heaviest, unit, withUnit = false),
                    Modifier.semantics { contentDescription = spoken },
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            trailing(exercise)
        },
        menu = menu?.let { build -> { build(exercise) } },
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

/** Como `AppChip`, pero repartiendo el ancho a partes iguales. */
@Composable
private fun Segment(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    val line = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier.heightIn(min = 48.dp).selectable(selected, role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).then(if (selected) Modifier.background(gym.ink) else Modifier.border(1.dp, line)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) gym.onInk else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun <T> MenuChip(title: String, value: T?, options: List<T>, label: (T) -> String, onPick: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AppChip(value != null, { open = true }, value?.let(label) ?: title, trailing = Icons.Outlined.ArrowDropDown)
        OptionMenu(open, { open = false }, options, label, onPick, none = "Cualquiera")
    }
}
