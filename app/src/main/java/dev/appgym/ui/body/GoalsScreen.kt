package dev.appgym.ui.body

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.BodyMeasure
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Goal
import dev.appgym.data.db.SetRow
import dev.appgym.domain.BodyCalc
import dev.appgym.domain.Fmt
import dev.appgym.domain.GoalStatus
import dev.appgym.domain.GoalType
import dev.appgym.domain.MeasureType
import dev.appgym.domain.Records
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.matches
import dev.appgym.domain.search
import dev.appgym.domain.searchWords
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.DatePickerSheet
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.Subscreen
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.library.Filters
import dev.appgym.ui.library.Indexed
import dev.appgym.ui.library.index
import dev.appgym.ui.library.search
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate

private class GoalsData(
    val goals: List<Goal>,
    val rows: List<SetRow>,
    val measures: List<BodyMeasure>,
    val indexed: List<Indexed>,
) {
    val exercises: List<Exercise> = indexed.map { it.exercise }
}

private class GoalsVm(val app: App) : ViewModel() {
    /** Fuera de la composición: ordena y pliega todo el catálogo. */
    private val indexed = app.db.exercises().all().map(::index).flowOn(Dispatchers.Default)

    val data = combine(
        app.db.body().goals(), app.db.workouts().setRows(), app.db.body().measures(), indexed, ::GoalsData,
    ).state(null)
}

/** Mejor marca del ejercicio en las series dadas, según el tipo de objetivo. */
private fun best(type: GoalType, rows: List<SetRow>): Double? {
    val records = Records.of(rows)
    return when (type) {
        GoalType.MAX_WEIGHT -> records.maxWeight
        GoalType.ONE_REP_MAX -> records.oneRepMax
        GoalType.MAX_REPS -> records.maxReps
        GoalType.MEASURE -> null
    }
}

/** Valor actual contando desde el día en que se creó el objetivo y hasta su fecha límite. */
private fun current(goal: Goal, data: GoalsData): Double {
    val from = Fmt.startOfDay(Fmt.localDate(goal.createdAt))
    val until = goal.deadline?.let { Fmt.startOfDay(Fmt.localDate(it).plusDays(1)) } ?: Long.MAX_VALUE
    if (goal.type == GoalType.MEASURE) {
        // La lista llega de la más reciente a la más antigua.
        return data.measures.firstOrNull { it.type == goal.measure && it.measuredAt >= from && it.measuredAt < until }?.value
            ?: goal.startValue
    }
    val rows = data.rows.filter { it.exerciseId == goal.exerciseId && it.startedAt >= from && it.startedAt < until }
    return maxOf(goal.startValue, best(goal.type, rows) ?: goal.startValue)
}

private fun goalText(type: GoalType, measure: MeasureType?, value: Double, weight: WeightUnit): String = when (type) {
    GoalType.MAX_REPS -> Fmt.num(value, 0)
    GoalType.MEASURE -> (measure ?: MeasureType.BODY_WEIGHT).unit.format(value, weight)
    else -> "${Fmt.num(value * weight.perKg, 1)} ${weight.label}"
}

@Composable
fun GoalsScreen(nav: NavController) {
    val vm = appViewModel { GoalsVm(it) }
    val data by vm.data.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    val weight = settings.weightUnit
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }

    val all = data
    Subscreen(
        editing.takeIf { all != null },
        onClose = { editing = null },
        content = { id ->
            if (all != null) GoalEditor(all.goals.firstOrNull { it.id == id }, all, weight, onClose = { editing = null }) { goal ->
                vm.app.scope.launch { vm.app.db.body().upsertGoal(goal) }
                editing = null
            }
        },
    ) {
        Screen(
            "Objetivos",
            onBack = { nav.popBackStack() },
            fab = {
                if (!all?.goals.isNullOrEmpty()) ExtendedFloatingActionButton(
                    text = { Text("Nuevo objetivo") },
                    icon = { Icon(Icons.Outlined.Add, "Nuevo objetivo") },
                    onClick = { editing = 0 },
                )
            },
        ) { padding ->
            if (all == null) return@Screen Loading(Modifier.padding(padding))
            LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (all.goals.isEmpty()) item {
                    EmptyState(
                        Icons.Outlined.Flag, "Sin objetivos",
                        "Fija una marca o una medida y sigue cuánto te falta.",
                        action = "Nuevo objetivo", onAction = { editing = 0 },
                    )
                }
                items(all.goals, key = { it.id }) { goal ->
                    GoalPanel(goal, all, weight, onEdit = { editing = goal.id }, onDelete = { deleting = goal.id })
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
        all?.goals?.firstOrNull { it.id == deleting }?.let { goal ->
            ConfirmDialog("Eliminar objetivo", "El historial de entrenos y medidas no se toca.", "Eliminar", { deleting = null }) {
                vm.app.scope.launch { vm.app.db.body().deleteGoal(goal) }
            }
        }
    }
}

@Composable
private fun GoalPanel(goal: Goal, data: GoalsData, weight: WeightUnit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val now = current(goal, data)
    val expired = goal.deadline?.let { Fmt.localDate(it).isBefore(LocalDate.now()) } == true
    val status = BodyCalc.goalStatus(goal.startValue, now, goal.targetValue, expired)
    val progress = BodyCalc.goalProgress(goal.startValue, now, goal.targetValue)
    val color = when (status) {
        GoalStatus.ACTIVE -> MaterialTheme.colorScheme.primary
        GoalStatus.REACHED -> MaterialTheme.gym.low
        GoalStatus.EXPIRED -> MaterialTheme.colorScheme.error
    }
    val title = if (goal.type == GoalType.MEASURE) goal.measure?.label.orEmpty()
    else data.exercises.firstOrNull { it.id == goal.exerciseId }?.name.orEmpty()
    fun text(v: Double) = goalText(goal.type, goal.measure, v, weight)

    Panel(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(goal.type.label, goal.deadline?.let { "hasta ${Fmt.day(it)}" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Tag(status.label, color)
            OverflowMenu(
                listOf(
                    MenuItem("Editar", Icons.Outlined.Edit, onClick = onEdit),
                    MenuItem("Eliminar", Icons.Outlined.Delete, danger = true, onClick = onDelete),
                )
            )
        }
        LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(vertical = 12.dp).height(8.dp), color = color)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat(text(goal.startValue), "Inicio")
            Stat(text(now), "Actual", color = color)
            Stat(text(goal.targetValue), "Meta")
        }
    }
}

private enum class Picking { NONE, EXERCISE, MEASURE }

@Composable
private fun GoalEditor(goal: Goal?, data: GoalsData, weight: WeightUnit, onClose: () -> Unit, onSave: (Goal) -> Unit) {
    var type by rememberSaveable { mutableStateOf(goal?.type ?: GoalType.MAX_WEIGHT) }
    var exerciseId by rememberSaveable { mutableStateOf(goal?.exerciseId) }
    var measure by rememberSaveable { mutableStateOf(goal?.measure) }
    var deadline by rememberSaveable { mutableStateOf(goal?.deadline) }
    var picking by rememberSaveable { mutableStateOf(Picking.NONE) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }

    fun field(type: GoalType, measure: MeasureType?, value: Double): String = Fmt.num(
        when (type) {
            GoalType.MAX_REPS -> value
            GoalType.MEASURE -> measure?.unit?.shown(value, weight) ?: value
            else -> value * weight.perKg
        }
    )

    fun parse(text: String): Double? = when (type) {
        GoalType.MAX_REPS -> Fmt.parse(text)?.takeIf { it >= 0 }
        GoalType.MEASURE -> measure?.unit?.stored(text, weight)
        // Con peso corporal o sin historial se puede partir de cero.
        else -> Fmt.parse(text)?.takeIf { it >= 0 }?.let { Fmt.toKg(it, weight) }
    }

    val initialStart = goal?.let { field(it.type, it.measure, it.startValue) }.orEmpty()
    val initialTarget = goal?.let { field(it.type, it.measure, it.targetValue) }.orEmpty()
    var startText by rememberSaveable { mutableStateOf(initialStart) }
    var targetText by rememberSaveable { mutableStateOf(initialTarget) }

    /** Propone como inicio el dato actual de la selección. */
    fun suggest() {
        val value = if (type == GoalType.MEASURE) data.measures.firstOrNull { it.type == measure }?.value
        else exerciseId?.let { id -> best(type, data.rows.filter { it.exerciseId == id }) }
        startText = value?.let { field(type, measure, it) }.orEmpty()
    }

    val isMeasure = type == GoalType.MEASURE
    // Sin cambios en el texto se conserva el valor exacto guardado.
    val same = goal != null && goal.type == type && goal.measure == measure
    val start = if (same && startText == initialStart) goal.startValue else parse(startText)
    val target = if (same && targetText == initialTarget) goal.targetValue else parse(targetText)
    val chosen = if (isMeasure) measure != null else exerciseId != null
    val problem = when {
        start == null || target == null -> null
        isMeasure && target == start -> "La meta tiene que ser distinta del valor inicial."
        !isMeasure && target <= start -> "La meta tiene que superar el valor inicial."
        else -> null
    }
    val symbol = when (type) {
        GoalType.MAX_REPS -> "reps"
        GoalType.MEASURE -> measure?.unit?.symbol(weight)
        else -> weight.label
    }

    Subscreen(
        picking.takeIf { it != Picking.NONE },
        onClose = { picking = Picking.NONE },
        content = { current ->
            val exercises = current == Picking.EXERCISE
            val find: (String) -> List<Option> = remember(data.indexed, exercises) {
                { query ->
                    if (exercises) {
                        search(data.indexed, emptyList(), query, Filters())
                            .map { Option(it.id.toString(), it.name, it.muscle.label) }
                    } else {
                        val words = searchWords(query)
                        MeasureType.entries.filter { it.search.matches(words) }.map { Option(it.name, it.label) }
                    }
                }
            }
            SearchPicker(
                title = if (exercises) "Elegir ejercicio" else "Elegir medida",
                find = find,
                onClose = { picking = Picking.NONE },
            ) { key ->
                if (exercises) exerciseId = key.toLong() else measure = MeasureType.valueOf(key)
                suggest()
                picking = Picking.NONE
            }
        },
    ) {
        Screen(
            if (goal == null) "Nuevo objetivo" else "Editar objetivo",
            onBack = onClose,
            bottomBar = {
                Button(
                    onClick = {
                        if (start == null || target == null) return@Button
                        val base = goal ?: Goal(type = type, startValue = start, targetValue = target)
                        onSave(
                            base.copy(
                                type = type,
                                exerciseId = exerciseId.takeUnless { isMeasure },
                                measure = measure.takeIf { isMeasure },
                                startValue = start,
                                targetValue = target,
                                deadline = deadline,
                            )
                        )
                    },
                    enabled = chosen && start != null && target != null && problem == null,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = Gutter, vertical = 12.dp),
                ) { Text("Guardar objetivo") }
            },
        ) { padding ->
            LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    ChipRow(GoalType.entries, { it == type }, { it.label }, {
                        if (it != type) {
                            type = it
                            targetText = ""
                            suggest()
                        }
                    })
                }
                item {
                    val name = if (isMeasure) measure?.label else data.exercises.firstOrNull { it.id == exerciseId }?.name
                    ListRow(
                        if (isMeasure) "Medida" else "Ejercicio",
                        detail = name ?: "Toca para elegir",
                        leading = { Icon(Icons.Outlined.Search, null) },
                        onClick = { picking = if (isMeasure) Picking.MEASURE else Picking.EXERCISE },
                    )
                }
                if (chosen) {
                    item {
                        DecimalField("Valor inicial", startText, { startText = it }, Modifier.padding(horizontal = Gutter), suffix = symbol)
                    }
                    item {
                        DecimalField(
                            "Meta", targetText, { targetText = it }, Modifier.padding(horizontal = Gutter),
                            suffix = symbol, isError = problem != null,
                        )
                        if (problem != null) Text(
                            problem, Modifier.padding(horizontal = Gutter, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                item {
                    ListRow(
                        "Fecha límite",
                        detail = deadline?.let { Fmt.day(it) } ?: "Sin fecha",
                        leading = { Icon(Icons.Outlined.Event, null) },
                        trailing = {
                            if (deadline != null) IconButton({ deadline = null }) { Icon(Icons.Outlined.Close, "Quitar fecha límite") }
                        },
                        onClick = { pickingDate = true },
                    )
                }
            }
        }
    }
    if (pickingDate) DatePickerSheet(deadline ?: System.currentTimeMillis(), { pickingDate = false }) { deadline = it }
}

private class Option(val key: String, val title: String, val detail: String? = null)

@Composable
private fun SearchPicker(title: String, find: (String) -> List<Option>, onClose: () -> Unit, onPick: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(find, query) { find(query) }
    Screen(title, onBack = onClose) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                OutlinedTextField(
                    query, { query = it },
                    Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
                    label = { Text("Buscar") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true,
                )
            }
            if (shown.isEmpty()) item {
                EmptyState(Icons.Outlined.Search, "Sin resultados", "Prueba con otra palabra.")
            }
            items(shown, key = { it.key }) { option ->
                ListRow(option.title, detail = option.detail, onClick = { onPick(option.key) })
            }
        }
    }
}
