package dev.appgym.ui.body

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.BodyMeasure
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureType
import dev.appgym.domain.WeightUnit
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Subscreen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.MeasureRoute
import dev.appgym.ui.nav.PhotosRoute
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.round

private class MeasuresVm(val app: App) : ViewModel() {
    val measures = app.db.body().measures().state(null)
}

@Composable
fun MeasuresScreen(nav: NavController) {
    val vm = appViewModel { MeasuresVm(it) }
    val measures by vm.measures.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var showEmpty by rememberSaveable { mutableStateOf(false) }

    val all = measures
    Subscreen(
        Unit.takeIf { adding },
        onClose = { adding = false },
        content = {
            AddMeasures(settings.weightUnit, onClose = { adding = false }) { rows, photoAt ->
                vm.app.scope.launch { rows.forEach { vm.app.db.body().upsertMeasure(it) } }
                adding = false
                if (photoAt != null) nav.navigate(PhotosRoute(addAt = photoAt))
            }
        },
    ) {
        Screen(
            "Medidas",
            onBack = { nav.popBackStack() },
            fab = {
                if (!all.isNullOrEmpty()) ExtendedFloatingActionButton(
                    text = { Text("Añadir medidas") },
                    icon = { Icon(Icons.Outlined.Add, "Añadir medidas") },
                    onClick = { adding = true },
                )
            },
        ) { padding ->
            if (all == null) return@Screen Loading(Modifier.padding(padding))
            val byType = all.groupBy { it.type }
            val empty = MeasureType.entries.filter { it !in byType }
            LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (byType.isEmpty()) item {
                    EmptyState(
                        Icons.Outlined.Straighten, "Sin medidas todavía",
                        "Apunta tu peso o tus perímetros para ver cómo cambian.",
                        action = "Añadir medidas", onAction = { adding = true },
                    )
                }
                items(MeasureType.entries.filter { it in byType }, key = { it.name }) { type ->
                    LatestPanel(type, byType.getValue(type), settings.weightUnit) { nav.navigate(MeasureRoute(type.name)) }
                }
                if (empty.isNotEmpty()) {
                    item {
                        ListRow(
                            "Sin datos (${empty.size})",
                            trailing = {
                                Icon(
                                    if (showEmpty) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    if (showEmpty) "Plegar" else "Desplegar",
                                )
                            },
                            onClick = { showEmpty = !showEmpty },
                        )
                    }
                    if (showEmpty) items(empty, key = { it.name }) { type ->
                        ListRow(type.label, onClick = { nav.navigate(MeasureRoute(type.name)) })
                    }
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }
}

/** [history] de la más reciente a la más antigua. */
@Composable
private fun LatestPanel(type: MeasureType, history: List<BodyMeasure>, weight: WeightUnit, onClick: () -> Unit) {
    val last = history.first()
    val change = history.getOrNull(1)?.let { round((type.unit.shown(last.value, weight) - type.unit.shown(it.value, weight)) * 10) / 10 }
    val delta = when {
        change == null -> "primera medición"
        change == 0.0 -> "sin cambios"
        else -> (if (change > 0) "+" else "−") + "${Fmt.num(abs(change), 1)} ${type.unit.symbol(weight)}"
    }
    Panel(onClick = onClick, padding = PaddingValues(0.dp)) {
        ListRow(
            type.label,
            detail = "${Fmt.day(last.measuredAt)} · $delta",
            trailing = {
                if (history.size > 1) Sparkline(history.take(12).reversed().map { it.value })
                Text(
                    type.unit.format(last.value, weight),
                    Modifier.align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
        )
    }
}

@Composable
private fun Sparkline(values: List<Double>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(width = 56.dp, height = 28.dp)) {
        val lo = values.min()
        val span = (values.max() - lo).takeIf { it > 0 }
        val dots = values.mapIndexed { i, v ->
            val y = span?.let { size.height * (1 - ((v - lo) / it).toFloat()) } ?: (size.height / 2)
            Offset(size.width * i / (values.size - 1), y)
        }
        val line = Path().apply { dots.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, 3.dp.toPx(), dots.last())
    }
}

@Composable
private fun AddMeasures(weight: WeightUnit, onClose: () -> Unit, onSave: (List<BodyMeasure>, photoAt: Long?) -> Unit) {
    var date by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var texts by rememberSaveable { mutableStateOf(mapOf<MeasureType, String>()) }
    val filled = texts.filterValues { it.isNotBlank() }
    val values = filled.mapValues { (type, text) -> type.unit.stored(text, weight) }
    val valid = values.isNotEmpty() && values.values.all { it != null }
    fun save(photoAt: Long? = null) =
        onSave(values.mapNotNull { (type, v) -> v?.let { BodyMeasure(type = type, value = it, measuredAt = date) } }, photoAt)
    Screen(
        "Añadir medidas",
        onBack = onClose,
        subtitle = "Rellena solo las que quieras guardar",
        bottomBar = {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = Gutter, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (values[MeasureType.BODY_WEIGHT] != null) OutlinedButton({ save(date) }, Modifier.fillMaxWidth(), enabled = valid) {
                    Icon(Icons.Outlined.AddAPhoto, null, Modifier.padding(end = 8.dp))
                    Text("Guardar y añadir foto")
                }
                Button({ save() }, Modifier.fillMaxWidth(), enabled = valid) { Text("Guardar medidas") }
            }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item { DateRow("Fecha", date) { date = it } }
            items(MeasureType.entries, key = { it.name }) { type ->
                val text = texts[type].orEmpty()
                DecimalField(
                    type.label, text, { texts = texts + (type to it) },
                    Modifier.padding(horizontal = Gutter, vertical = 4.dp),
                    suffix = type.unit.symbol(weight),
                    isError = text.isNotBlank() && type.unit.stored(text, weight) == null,
                )
            }
        }
    }
}
