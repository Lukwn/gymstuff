package dev.appgym.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Program
import dev.appgym.data.db.Workout
import dev.appgym.data.repo.allSets
import dev.appgym.domain.Fmt
import dev.appgym.domain.SearchText
import dev.appgym.domain.Totals
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.matches
import dev.appgym.domain.searchWords
import dev.appgym.domain.sessionOf
import dev.appgym.domain.totals
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appFieldColors
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.state
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private class Entry(val item: WorkoutItem, val texts: List<SearchText>)

private class Month(val month: YearMonth, val totals: Totals, val items: List<WorkoutItem>)

private class HistoryData(
    val empty: Boolean,
    val programs: List<Program>,
    val programId: Long?,
    val pending: List<WorkoutItem>,
    val months: List<Month>,
    val unit: WeightUnit,
    val firstDay: Int,
)

private class HistoryVm(app: App) : ViewModel() {
    val query = MutableStateFlow("")
    val program = MutableStateFlow<Long?>(null)

    private val entries = app.db.workouts().all().map { list ->
        val names = HashMap<Long, SearchText>()
        list.map { full ->
            val w = full.workout
            val session = sessionOf(w.id, Fmt.localDate(w.startedAt), w.durationSec ?: 0, full.allSets)
            val texts = listOf(SearchText(w.name)) + full.unsorted.map { (_, e) ->
                names.getOrPut(e.id) { SearchText(e.name, e.nameEn, e.alias) }
            }
            Entry(WorkoutItem(w, session), texts)
        }
    }

    val state = combine(entries, app.db.programs().all(), query, program, app.settings.state) { entries, programs, query, programId, settings ->
        val used = entries.mapTo(HashSet()) { it.item.workout.programId }
        val options = programs.map { it.program }.filter { it.id in used }
        val selected = programId?.takeIf { id -> options.any { it.id == id } }
        val words = searchWords(query)
        val found = entries
            .filter { entry ->
                (selected == null || entry.item.workout.programId == selected) &&
                    (words.isEmpty() || entry.texts.any { it.matches(words) })
            }
            .map { it.item }
        val (done, pending) = found.partition { it.workout.status == WorkoutStatus.DONE }
        HistoryData(
            empty = entries.isEmpty(),
            programs = options,
            programId = selected,
            pending = pending.sortedBy { it.workout.startedAt },
            months = done.groupBy { YearMonth.from(it.session.date) }
                .map { (month, items) -> Month(month, totals(items.map { it.session }), items) },
            unit = settings.weightUnit,
            firstDay = settings.firstDayOfWeek,
        )
    }.flowOn(Dispatchers.Default).state(null)
}

/** El mes y, a su derecha, sus cifras. */
@Composable
private fun MonthHeader(m: Month, unit: WeightUnit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(colors.background).ruleBottom(colors.outlineVariant)
            .padding(start = Gutter, end = Gutter, top = 20.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            monthTitle(m.month), Modifier.weight(1f).alignByBaseline().semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            "${workoutsText(m.totals.workouts)} · ${Fmt.volume(m.totals.volumeKg, unit)}",
            Modifier.alignByBaseline(),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun HistoryRow(nav: NavController, item: WorkoutItem, unit: WeightUnit, menu: (Workout) -> List<MenuItem>) {
    val w = item.workout
    val s = item.session
    val day = Fmt.date(w.startedAt, "d MMM")
    ListRow(
        w.name,
        detail = when (w.status) {
            WorkoutStatus.PLANNED -> "$day · Planificado · ${Fmt.time(w.startedAt)}"
            WorkoutStatus.ACTIVE -> "$day · En curso"
            WorkoutStatus.DONE -> "$day · ${Fmt.duration(s.durationSec)} · ${Fmt.volume(s.volumeKg, unit)}"
        },
        trailing = if (w.status != WorkoutStatus.DONE) null else {
            { Text(seriesText(s.sets), style = MaterialTheme.typography.headlineSmall) }
        },
        menu = { menu(w) },
        onClick = { nav.open(w) },
    )
}

@Composable
internal fun HistoryScreen(nav: NavController) {
    val vm = appViewModel { HistoryVm(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val text by vm.query.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val workoutMenu = rememberWorkoutMenu(nav)

    Screen("Historial", onBack = { nav.popBackStack() }) { padding ->
        val data = state ?: return@Screen Loading()
        // El margen de arriba va fuera de la lista: así los meses se quedan fijos bajo la barra.
        LazyColumn(
            Modifier.padding(top = padding.calculateTopPadding()),
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding()),
        ) {
            if (data.empty) {
                item { EmptyState(Icons.Outlined.History, "Aún no hay entrenos", "Los que registres o planifiques aparecerán aquí.") }
                return@LazyColumn
            }
            item(key = "calendar") {
                val days = remember(data) { (data.pending + data.months.flatMap { it.items }).groupBy { it.session.date } }
                Calendar(
                    YearMonth.parse(month), LocalDate.MIN, data.firstDay, days,
                    onMonth = { month = it.toString() },
                    onDay = { day -> days[day]?.firstOrNull()?.let { nav.open(it.workout) } },
                    top = 4.dp,
                )
            }
            item(key = "search") {
                OutlinedTextField(
                    text, { vm.query.value = it },
                    Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 16.dp, bottom = 4.dp),
                    placeholder = { Text("Buscar por entreno o ejercicio") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (text.isNotEmpty()) IconButton({ vm.query.value = "" }) { Icon(Icons.Outlined.Close, "Borrar búsqueda") }
                    },
                    singleLine = true,
                    colors = appFieldColors(),
                )
            }
            if (data.programs.isNotEmpty()) item {
                ChipRow(
                    listOf<Program?>(null) + data.programs,
                    { it?.id == data.programId },
                    { it?.name ?: "Todas las rutinas" },
                    { vm.program.value = it?.id },
                )
            }
            if (data.pending.isEmpty() && data.months.isEmpty()) item {
                EmptyState(Icons.Outlined.Search, "Sin resultados", "Prueba con otro nombre o quita el filtro de rutina.")
            }
            if (data.pending.isNotEmpty()) {
                item { SectionTitle("Planificados y en curso") }
                items(data.pending, key = { it.workout.id }) { HistoryRow(nav, it, data.unit, workoutMenu) }
            }
            data.months.forEach { m ->
                stickyHeader(key = m.month.toString()) { MonthHeader(m, data.unit) }
                items(m.items, key = { it.workout.id }) { HistoryRow(nav, it, data.unit, workoutMenu) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
