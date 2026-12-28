package dev.appgym.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.SetRow
import dev.appgym.domain.Fmt
import dev.appgym.domain.Metric
import dev.appgym.domain.Period
import dev.appgym.domain.Stall
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.bestForReps
import dev.appgym.domain.bestSet
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.ChartPoint
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkAccent
import dev.appgym.ui.components.LineChart
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.nav.WorkoutResultsRoute
import dev.appgym.ui.theme.gym
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

private val repTargets = listOf(1, 3, 5, 8, 10, 12)

private class Record(val title: String, val value: String, val set: SetRow)

private class PastSession(val workoutId: Long, val startedAt: Long, val sets: String)

private class ExerciseData(
    val name: String,
    /** La más reciente primero. */
    val history: List<PastSession>,
    /** Solo las magnitudes con algún dato. */
    val progress: Map<Metric, List<ChartPoint>>,
    val records: List<Record>,
    val byReps: List<Record>,
    val unit: WeightUnit,
    val stall: Stall<SetRow>?,
)

private fun show(metric: Metric, value: Double, unit: WeightUnit): String = when (metric) {
    Metric.ONE_REP_MAX, Metric.WEIGHT -> "${Fmt.num(value * unit.perKg, 1)} ${unit.label}"
    Metric.VOLUME -> Fmt.volume(value, unit)
    Metric.REPS -> "${Fmt.num(value)} reps"
    Metric.TIME -> Fmt.clock(value.roundToLong())
    Metric.DISTANCE -> Fmt.distance(value)
}

private class ExerciseStatsVm(val app: App, id: Long) : ViewModel() {
    val state = combine(
        app.db.exercises().observe(id), app.db.workouts().setRowsOf(id), app.db.workouts().headers(), app.settings.state,
    ) { exercise, rows, headers, settings ->
        val unit = settings.weightUnit
        val sessions = rows.groupBy { it.workoutId }.values.toList()
        ExerciseData(
            name = exercise?.name.orEmpty(),
            history = sessions.asReversed().map { sets ->
                PastSession(sets.first().workoutId, sets.first().startedAt, Fmt.sets(sets, unit))
            },
            progress = Metric.entries.associateWith { metric ->
                sessions.mapNotNull { sets -> metric.ofSession(sets)?.let { ChartPoint(sets.first().startedAt, it) } }
            }.filterValues { it.isNotEmpty() },
            records = Metric.entries.mapNotNull { metric ->
                bestSet(rows, metric)?.let {
                    val title = if (metric == Metric.VOLUME) "Volumen en una serie" else metric.label
                    Record(title, show(metric, metric.of(it)!!, unit), it)
                }
            },
            byReps = repTargets.mapNotNull { reps ->
                bestForReps(rows, reps)?.let {
                    Record(if (reps == 1) "1 repetición" else "$reps repeticiones", show(Metric.WEIGHT, it.weightKg!!, unit), it)
                }
            },
            unit = unit,
            stall = exercise?.let {
                val trained = headers.filter { w -> w.status == WorkoutStatus.DONE }.map { w -> Fmt.localDate(w.startedAt) }
                stallOf(it, rows, trained, LocalDate.now())
            },
        )
    }.flowOn(Dispatchers.Default).state(null)
}

private val tabs = listOf("Historial", "Progreso", "Récords")

/** Las tres vistas como palabras a partes iguales; la elegida, subrayada en tinta. */
@Composable
private fun Tabs(selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = MaterialTheme.gym.ink
    Row(Modifier.fillMaxWidth().ruleBottom(colors.outlineVariant).selectableGroup()) {
        tabs.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 52.dp).selectable(on, role = Role.Tab, onClick = { onSelect(i) })
                    .drawBehind {
                        if (on) {
                            val thick = 3.dp.toPx()
                            drawRect(ink, Offset(0f, size.height - thick), Size(size.width, thick))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.headlineSmall, color = if (on) ink else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ExerciseStatsScreen(nav: NavController, id: Long) {
    val vm = appViewModel { ExerciseStatsVm(it, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var metric by rememberSaveable { mutableStateOf<Metric?>(null) }
    var period by rememberSaveable { mutableStateOf(Period.ALL) }

    Screen(
        state?.name ?: "Ejercicio",
        onBack = { nav.popBackStack() },
        actions = {
            IconButton({
                // Si se llegó desde la ficha se vuelve a ella en vez de apilar otra.
                if (!nav.popBackStack(ExerciseRoute(id), inclusive = false)) nav.navigate(ExerciseRoute(id))
            }) { Icon(Icons.Outlined.Info, "Ver ejercicio") }
        },
    ) { padding ->
        val data = state ?: return@Screen Loading()
        if (data.history.isEmpty()) return@Screen EmptyState(
            Icons.Outlined.FitnessCenter, "Aún no has hecho este ejercicio",
            "Regístralo en un entreno y aquí verás tu historial y tus marcas.",
            Modifier.padding(padding),
        )
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            Tabs(tab) { tab = it }
            val bottom = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp)
            val shown = metric?.takeIf { it in data.progress } ?: data.progress.keys.firstOrNull()
            // El valor de cada sesión en la magnitud elegida, por su fecha.
            val values = data.progress[shown].orEmpty().associate { it.x to it.y }
            // Una lista por pestaña: las sesiones se repiten en dos y, compartiéndola, la de progreso se abría pasado el gráfico.
            val list = key(tab) { rememberLazyListState() }
            LazyColumn(Modifier.weight(1f), list, contentPadding = bottom) {
                when (tab) {
                    0 -> items(data.history, key = { it.workoutId }) { s ->
                        SessionRow(s, shown?.let { m -> values[s.startedAt]?.let { show(m, it, data.unit) } }) {
                            nav.navigate(WorkoutResultsRoute(s.workoutId))
                        }
                    }
                    1 -> {
                        data.stall?.let { stall -> item { StallPanel(stall.best, data.unit) { muteStall(vm.app, id) } } }
                        if (shown == null) item {
                            EmptyState(Icons.Outlined.FitnessCenter, "Sin datos que dibujar", "Anota peso, repeticiones, tiempo o distancia en tus series.")
                        } else {
                            val range = period.range(LocalDate.now())
                            val points = data.progress.getValue(shown).filter { range == null || Fmt.localDate(it.x) in range }
                            item {
                                if (points.isEmpty()) Text("Sin sesiones en este periodo. Elige uno más largo.", Modifier.padding(Gutter))
                                else Column {
                                    Latest(shown, points, period, data.unit)
                                    LineChart(points, shown.label, zone = true, format = { show(shown, it, data.unit) })
                                }
                            }
                            item { ChipRow(Period.entries, { it == period }, { it.label }, { period = it }) }
                            item { ChipRow(data.progress.keys.toList(), { it == shown }, { it.label }, { metric = it }) }
                            val inRange = points.mapTo(HashSet()) { it.x }
                            items(data.history.filter { it.startedAt in inRange }, key = { it.workoutId }) { s ->
                                SessionRow(s, show(shown, values.getValue(s.startedAt), data.unit)) {
                                    nav.navigate(WorkoutResultsRoute(s.workoutId))
                                }
                            }
                        }
                    }
                    else -> {
                        if (data.records.isEmpty()) item {
                            EmptyState(Icons.Outlined.FitnessCenter, "Sin marcas todavía", "Las series de calentamiento no cuentan para los récords.")
                        } else {
                            item { RecordPanel(nav, data.records, data.unit) }
                            if (data.byReps.isNotEmpty()) {
                                item { SectionTitle("Mejor peso con al menos") }
                                item { RecordPanel(nav, data.byReps, data.unit) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionRow(session: PastSession, value: String?, onClick: () -> Unit) {
    ListRow(
        Fmt.day(session.startedAt), detail = session.sets,
        trailing = value?.let { { Text(it, style = MaterialTheme.typography.headlineSmall) } },
        onClick = onClick,
    )
}

/** El último valor del periodo a lo grande, con lo que ha cambiado desde el primero. */
@Composable
private fun Latest(metric: Metric, points: List<ChartPoint>, period: Period, unit: WeightUnit) {
    val last = points.maxBy { it.x }
    val first = points.minBy { it.x }
    val text = show(metric, last.y, unit)
    val change = if (points.size < 2) "" else {
        val diff = last.y - first.y
        val since = when (period) {
            Period.ALL -> "desde ${Fmt.day(first.x)}"
            Period.YEAR -> "en un año"
            else -> "en ${period.label}"
        }
        " · ${if (diff < 0) "−" else "+"}${show(metric, abs(diff), unit)} $since"
    }
    Column(Modifier.padding(start = Gutter, end = Gutter, top = 16.dp, bottom = 16.dp)) {
        BigNumber(text.substringBeforeLast(' '), unit = if (' ' in text) text.substringAfterLast(' ') else "", size = 112.dp)
        Text(metric.label + change, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun StallPanel(best: SetRow, unit: WeightUnit, onIgnore: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 16.dp)) {
        Text("Sin mejorar en tus 4 últimas sesiones", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Mejor serie: ${Fmt.set(best, unit)} · ${Fmt.day(best.startedAt)}",
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        InkAccent { TextButton(onIgnore, Modifier.align(Alignment.End).heightIn(min = 48.dp)) { Text("Ignorar") } }
    }
    Rule()
}

@Composable
private fun RecordPanel(nav: NavController, records: List<Record>, unit: WeightUnit) {
    Column(Modifier.ruleTop(MaterialTheme.colorScheme.outlineVariant)) {
        records.forEach { r ->
            ListRow(
                r.title,
                detail = "${Fmt.day(r.set.startedAt)} · ${Fmt.set(r.set, unit)}",
                trailing = { Text(r.value, style = MaterialTheme.typography.headlineMedium) },
                onClick = { nav.navigate(WorkoutResultsRoute(r.set.workoutId)) },
            )
        }
    }
}
