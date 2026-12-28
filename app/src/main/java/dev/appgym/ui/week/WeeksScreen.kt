package dev.appgym.ui.week

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.App
import dev.appgym.domain.Fmt
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.bySeries
import dev.appgym.domain.isWork
import dev.appgym.domain.weekRangeShort
import dev.appgym.domain.weekStart
import dev.appgym.ui.components.AccentZone
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

private class PastWeek(val start: LocalDate, val days: Int, val series: Int)

private class WeeksVm(app: App) : ViewModel() {
    /** Las semanas ya terminadas con entrenos, la más reciente primero. */
    val state = combine(app.db.workouts().headers(), app.db.workouts().setRows(), app.settings.flow) { headers, rows, settings ->
        val first = settings.firstDayOfWeek
        val current = weekStart(LocalDate.now(), first)
        fun weekOf(millis: Long) = weekStart(Fmt.localDate(millis), first)
        val sets = rows.filter { it.isWork }.groupBy { weekOf(it.startedAt) }
        headers.filter { it.status == WorkoutStatus.DONE }.groupBy { weekOf(it.startedAt) }
            .filterKeys { it < current }
            .map { (start, list) ->
                PastWeek(start, list.map { Fmt.localDate(it.startedAt) }.distinct().size, sets[start].orEmpty().bySeries().size)
            }
            .sortedByDescending { it.start }
    }.flowOn(Dispatchers.Default).state(null)
}

@Composable
internal fun WeeksScreen(onBack: () -> Unit, onOpen: (LocalDate) -> Unit) {
    val vm = appViewModel { WeeksVm(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    Screen("Resumen semanal", onBack = onBack) { padding ->
        val weeks = state ?: return@Screen Loading()
        LazyColumn(contentPadding = padding) {
            if (weeks.isEmpty()) item {
                EmptyState(
                    Icons.Outlined.DateRange, "Aún no hay semanas",
                    "Cuando termine una semana con entrenos, aquí tendrás su resumen.",
                )
            }
            itemsIndexed(weeks, key = { _, it -> it.start.toEpochDay() }) { i, week ->
                val year = if (week.start.year == LocalDate.now().year) "" else " ${week.start.year}"
                val dates = weekRangeShort(week.start) + year
                val days = if (week.days == 1) "1 día" else "${week.days} días"
                val series = if (week.series == 1) "1 serie" else "${week.series} series"
                // La última semana manda; las demás, en filas.
                if (i == 0) AccentZone(Modifier.clickable(role = Role.Button) { onOpen(week.start) }) {
                    Text("$dates · $series", style = MaterialTheme.typography.titleSmall)
                    BigTitle(days, Modifier.padding(top = 8.dp), maxHeight = 56.dp)
                } else ListRow(
                    dates, detail = series,
                    trailing = { Text(days, style = MaterialTheme.typography.headlineSmall) },
                    onClick = { onOpen(week.start) },
                )
            }
        }
    }
}
