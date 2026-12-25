package dev.appgym.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.domain.Bucket
import dev.appgym.domain.DateRange
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import dev.appgym.domain.MuscleWeek
import dev.appgym.domain.Period
import dev.appgym.domain.Totals
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.bucketFor
import dev.appgym.domain.grouped
import dev.appgym.domain.bySeries
import dev.appgym.domain.isWork
import dev.appgym.domain.muscleSets
import dev.appgym.domain.muscleWeeks
import dev.appgym.domain.totals
import dev.appgym.ui.components.Bar
import dev.appgym.ui.components.BarChart
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MuscleMap
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

private class Chart(val title: String, val bars: List<Bar>, val suffix: String)

private class StatsData(
    val period: Period,
    val totals: Totals,
    val bucket: Bucket,
    val charts: List<Chart>,
    val muscles: Map<Muscle, Double>,
    /** No depende del periodo. */
    val weeks: List<MuscleWeek>,
    val unit: WeightUnit,
)

private class StatisticsVm(app: App) : ViewModel() {
    val period = MutableStateFlow(Period.QUARTER)

    private val log = combine(app.db.workouts().headers(), app.db.workouts().setRows()) { headers, rows ->
        workoutItems(headers, rows) to rows
    }

    val state = combine(log, period, app.settings.state) { (items, rows), period, settings ->
        val today = LocalDate.now()
        val all = items.doneSessions
        val range = period.range(today)
            ?: DateRange(all.minOfOrNull { it.date } ?: today, maxOf(today, all.maxOfOrNull { it.date } ?: today))
        val sessions = all.filter { it.date in range }
        val ids = sessions.mapTo(HashSet()) { it.id }
        val bucket = bucketFor(range)
        val groups = grouped(sessions, range, bucket, settings.firstDayOfWeek)
        fun chart(title: String, suffix: String, value: (Totals) -> Double) = Chart(
            title,
            groups.map { (start, t) ->
                val at = Fmt.startOfDay(start)
                if (bucket == Bucket.WEEK) Bar(Fmt.date(at, "d/M"), value(t), "Semana del ${Fmt.date(at, "d MMM")}")
                else Bar(Fmt.date(at, "MMM"), value(t), Fmt.date(at, "MMMM yyyy"))
            },
            suffix,
        )
        val unit = settings.weightUnit
        StatsData(
            period = period,
            totals = totals(sessions),
            bucket = bucket,
            charts = listOf(
                chart("Volumen", " ${unit.label}") { it.volumeKg * unit.perKg },
                chart("Entrenos", "") { it.workouts.toDouble() },
                chart("Duración", " min") { it.durationSec / 60.0 },
                chart("Series", "") { it.sets.toDouble() },
            ),
            muscles = muscleSets(rows.filter { it.isWork && it.workoutId in ids }.bySeries().map { it.first().muscle to it.first().secondary }),
            weeks = muscleWeeks(
                rows.filter { it.isWork }.bySeries().map { it.first() }
                    .map { Triple(Fmt.localDate(it.startedAt), it.muscle, it.secondary) },
                today, settings.firstDayOfWeek,
            ),
            unit = unit,
        )
    }.flowOn(Dispatchers.Default).state(null)
}

@Composable
internal fun StatisticsScreen(nav: NavController) {
    val vm = appViewModel { StatisticsVm(it) }
    val state by vm.state.collectAsStateWithLifecycle()

    Screen("Estadísticas", onBack = { nav.popBackStack() }) { padding ->
        val data = state ?: return@Screen Loading()
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ChipRow(Period.entries, { it == data.period }, { it.label }, { vm.period.value = it }) }
            if (data.totals.workouts == 0) item {
                EmptyState(
                    Icons.Outlined.BarChart, "Sin entrenos en este periodo",
                    "Elige un periodo más largo o registra un entreno.",
                )
            } else {
                item { TotalsPanel(data) }
                items(data.charts, key = { it.title }) { c ->
                    SectionTitle("${c.title} por ${if (data.bucket == Bucket.WEEK) "semana" else "mes"}")
                    Panel {
                        BarChart(c.bars, c.title, format = { Fmt.big(it) + c.suffix })
                    }
                }
                if (data.muscles.isNotEmpty()) item {
                    SectionTitle("Series por músculo")
                    Panel {
                        MuscleMap(
                            data.muscles.mapValues { (it.value / data.muscles.values.max()).toFloat() },
                            Modifier.padding(horizontal = 24.dp),
                        )
                        Spacer(Modifier.height(20.dp))
                        MuscleBars(data.muscles)
                    }
                }
            }
            if (data.weeks.isNotEmpty()) item {
                SectionTitle("Esta semana por músculo")
                WeekPanel(data.weeks)
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun WeekPanel(weeks: List<MuscleWeek>) {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    @Composable fun line(name: String, sets: String, average: String, style: TextStyle, color: Color = Color.Unspecified) = Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
    ) {
        Text(name, Modifier.weight(1f), style = style, color = color)
        Text(sets, Modifier.width(96.dp), style = style, color = color, textAlign = TextAlign.End)
        Text(average, Modifier.width(64.dp), style = style, color = color, textAlign = TextAlign.End)
    }
    Panel {
        line("", "Esta semana", "Media", MaterialTheme.typography.labelMedium, soft)
        weeks.forEach { w ->
            line(w.muscle.label, Fmt.num(w.sets, 1), w.average?.let { Fmt.num(it, 1) } ?: "—", MaterialTheme.typography.bodyMedium)
        }
        Text(
            "Media de las 4 semanas anteriores. No depende del periodo elegido.",
            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = soft,
        )
    }
}

@Composable
private fun TotalsPanel(data: StatsData) {
    val t = data.totals
    Panel {
        Row(Modifier.fillMaxWidth()) {
            Stat("${t.workouts}", "Entrenos", Modifier.weight(1f))
            Stat("${t.sets}", "Series", Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            Stat(Fmt.volume(t.volumeKg, data.unit), "Volumen", Modifier.weight(1f))
            Stat(Fmt.duration(t.durationSec), "Tiempo", Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        val effort = t.effort
        if (effort == null) Text("Anota el esfuerzo en tus series para ver la media.")
        else Stat("${Fmt.num(effort, 1)} de ${Effort.MAX.value}", "Esfuerzo medio: ${Effort.of(effort.roundToInt())?.label?.lowercase()}")
    }
}
