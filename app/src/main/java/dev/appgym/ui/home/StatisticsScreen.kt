package dev.appgym.ui.home

import dev.appgym.ui.components.BigFigure
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import dev.appgym.domain.bySeries
import dev.appgym.domain.grouped
import dev.appgym.domain.isWork
import dev.appgym.domain.muscleSets
import dev.appgym.domain.muscleWeeks
import dev.appgym.domain.totals
import dev.appgym.ui.components.Bar
import dev.appgym.ui.components.BarChart
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.components.state
import dev.appgym.ui.figure.MuscleBars
import dev.appgym.ui.figure.MuscleZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.LocalDate
import kotlin.math.roundToInt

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
        LazyColumn(contentPadding = padding) {
            item { ChipRow(Period.entries, { it == data.period }, { it.label }, { vm.period.value = it }, Modifier.padding(bottom = 8.dp)) }
            if (data.totals.workouts == 0) item {
                EmptyState(
                    Icons.Outlined.BarChart, "Sin entrenos en este periodo",
                    "Elige un periodo más largo o registra un entreno.",
                )
            } else {
                item { PeriodChart(data.charts.first(), data.bucket) }
                item { TotalsPanel(data) }
                items(data.charts.drop(1), key = { it.title }) { PeriodChart(it, data.bucket) }
                if (data.muscles.isNotEmpty()) item {
                    SectionTitle("Series por músculo")
                    MuscleZone(data.muscles)
                    MuscleBars(data.muscles, Modifier.padding(top = 6.dp))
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
private fun PeriodChart(chart: Chart, bucket: Bucket) {
    SectionTitle("${chart.title} por ${if (bucket == Bucket.WEEK) "semana" else "mes"}")
    Panel {
        BarChart(chart.bars, chart.title, format = { Fmt.big(it) + chart.suffix })
    }
}

@Composable
private fun WeekPanel(weeks: List<MuscleWeek>) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val line = colors.outlineVariant
    val soft = colors.onSurfaceVariant
    @Composable fun row(
        name: String, sets: String, average: String, nameStyle: TextStyle, style: TextStyle,
        nameColor: Color = Color.Unspecified, color: Color = Color.Unspecified, averageColor: Color = soft,
    ) = Row(
        Modifier.fillMaxWidth().ruleBottom(line, Gutter).padding(horizontal = Gutter, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(name, Modifier.weight(1f).alignByBaseline(), style = nameStyle, color = nameColor)
        Text(sets, Modifier.width(96.dp).alignByBaseline(), style = style, color = color, textAlign = TextAlign.End)
        Text(average, Modifier.width(64.dp).alignByBaseline(), style = style, color = averageColor, textAlign = TextAlign.End)
    }
    Column(Modifier.ruleTop(line)) {
        row("", "Esta semana", "Media", type.labelMedium, type.labelMedium, color = soft)
        weeks.forEach { w ->
            row(
                w.muscle.label, Fmt.num(w.sets, 1), w.average?.let { Fmt.num(it, 1) } ?: "—",
                type.bodyMedium, type.headlineSmall,
            )
        }
        Text(
            "Media de las 4 semanas anteriores. No depende del periodo elegido.",
            Modifier.padding(horizontal = Gutter, vertical = 10.dp), style = type.bodySmall, color = soft,
        )
    }
}

@Composable
private fun TotalsPanel(data: StatsData) {
    val t = data.totals
    val effort = t.effort
    FigureGrid(
        listOfNotNull(
            "${t.workouts}" to "Entrenos",
            "${t.sets}" to "Series",
            Fmt.volume(t.volumeKg, data.unit) to "Volumen",
            Fmt.duration(t.durationSec) to "Tiempo",
            effort?.let { "${Fmt.num(it, 1)} de ${Effort.MAX.value}" to "Esfuerzo medio: ${Effort.of(it.roundToInt())?.label?.lowercase()}" },
        )
    )
    if (effort == null) Text(
        "Anota el esfuerzo en tus series para ver la media.",
        Modifier.padding(horizontal = Gutter, vertical = 10.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Cifras de dos en dos, separadas por filetes; una suelta al final ocupa la fila entera. */
@Composable
private fun FigureGrid(figures: List<Pair<String, String>>) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Column {
        Rule()
        figures.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                pair.forEachIndexed { i, (value, label) ->
                    if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(line))
                    Column(Modifier.weight(1f).padding(horizontal = Gutter, vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                        BigFigure(value)
                        Text(
                            label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Rule()
        }
    }
}
