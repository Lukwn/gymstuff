package dev.appgym.ui.body

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.BodyMeasure
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureType
import dev.appgym.domain.WeightUnit
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.ChartPoint
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.LineChart
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Subscreen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.MeasureRoute
import dev.appgym.ui.nav.PhotosRoute
import kotlinx.coroutines.launch
import java.time.temporal.ChronoUnit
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
            bottomBar = if (all.isNullOrEmpty()) null else ({
                InkButton("Añadir medidas", { adding = true }, Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp))
            }),
        ) { padding ->
            if (all == null) return@Screen Loading(Modifier.padding(padding))
            val byType = all.groupBy { it.type }
            val empty = MeasureType.entries.filter { it !in byType }
            LazyColumn(contentPadding = padding) {
                if (byType.isEmpty()) item {
                    EmptyState(
                        Icons.Outlined.Straighten, "Sin medidas todavía",
                        "Apunta tu peso o tus perímetros para ver cómo cambian.",
                        action = "Añadir medidas", onAction = { adding = true },
                    )
                }
                val bodyWeight = byType[MeasureType.BODY_WEIGHT]
                if (bodyWeight != null) item(key = "weight") {
                    BodyWeight(bodyWeight, settings.weightUnit) { nav.navigate(MeasureRoute(MeasureType.BODY_WEIGHT.name)) }
                }
                items(MeasureType.entries.filter { it in byType && it != MeasureType.BODY_WEIGHT }, key = { it.name }) { type ->
                    LatestRow(type, byType.getValue(type), settings.weightUnit) { nav.navigate(MeasureRoute(type.name)) }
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
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

/** El cambio de [before] a [now] con las cifras ya redondeadas, para que cuadre con lo que se ve. */
private fun delta(type: MeasureType, now: BodyMeasure, before: BodyMeasure?, weight: WeightUnit): String {
    if (before == null) return "primera medición"
    val change = round((type.unit.shown(now.value, weight) - type.unit.shown(before.value, weight)) * 10) / 10
    if (change == 0.0) return "sin cambios"
    return (if (change > 0) "+" else "−") + "${Fmt.num(abs(change), 1)} ${type.unit.symbol(weight)}"
}

/** [history] de la más reciente a la más antigua. */
@Composable
private fun BodyWeight(history: List<BodyMeasure>, weight: WeightUnit, onClick: () -> Unit) {
    val type = MeasureType.BODY_WEIGHT
    val last = history.first()
    val date = Fmt.localDate(last.measuredAt)
    // Solo se habla de «un mes» si hay una pesada de hace más o menos ese tiempo.
    val monthAgo = history.firstOrNull { ChronoUnit.DAYS.between(Fmt.localDate(it.measuredAt), date) in 28..45 }
    val previous = history.getOrNull(1)
    val change = when {
        monthAgo != null -> "${delta(type, last, monthAgo, weight)} en un mes"
        previous != null -> "${delta(type, last, previous, weight)} desde el ${Fmt.day(previous.measuredAt)}"
        else -> "primera medición"
    }
    Column(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Ver ${type.label}", onClick = onClick)
            .padding(horizontal = Gutter, vertical = 12.dp),
    ) {
        BigNumber(Fmt.num(type.unit.shown(last.value, weight), 1), unit = type.unit.symbol(weight))
        Text(
            "$change · ${Fmt.day(last.measuredAt)}",
            Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.titleSmall,
        )
    }
    if (history.size > 1) LineChart(
        history.map { ChartPoint(it.measuredAt, type.unit.shown(it.value, weight)) },
        type.label,
        zone = true,
        title = type.label,
        format = { "${Fmt.num(it, 1)} ${type.unit.symbol(weight)}" },
    )
}

@Composable
private fun LatestRow(type: MeasureType, history: List<BodyMeasure>, weight: WeightUnit, onClick: () -> Unit) {
    val last = history.first()
    ListRow(
        type.label,
        detail = "${Fmt.day(last.measuredAt)} · ${delta(type, last, history.getOrNull(1), weight)}",
        trailing = { Text(type.unit.format(last.value, weight), style = MaterialTheme.typography.headlineSmall, maxLines = 1) },
        onClick = onClick,
    )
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
                if (values[MeasureType.BODY_WEIGHT] != null) GhostButton(
                    "Guardar y añadir foto", { save(date) }, Modifier.fillMaxWidth(), enabled = valid,
                )
                InkButton("Guardar medidas", { save() }, Modifier.fillMaxWidth(), enabled = valid)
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
