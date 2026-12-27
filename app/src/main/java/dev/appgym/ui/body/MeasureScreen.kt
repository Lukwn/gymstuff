package dev.appgym.ui.body

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import dev.appgym.ui.components.ChartPoint
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.LineChart
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import kotlinx.coroutines.launch

private class MeasureVm(val app: App, type: MeasureType) : ViewModel() {
    val history = app.db.body().measuresOf(type).state(null)
}

@Composable
fun MeasureScreen(nav: NavController, type: MeasureType) {
    val vm = appViewModel { MeasureVm(it, type) }
    val history by vm.history.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    val weight = settings.weightUnit
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val all = history

    Screen(
        type.label,
        onBack = { nav.popBackStack() },
        fab = {
            if (!all.isNullOrEmpty()) ExtendedFloatingActionButton(
                text = { Text("Añadir") },
                icon = { Icon(Icons.Outlined.Add, "Añadir") },
                onClick = { editing = 0 },
            )
        },
    ) { padding ->
        if (all == null) return@Screen Loading(Modifier.padding(padding))
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (all.isEmpty()) item {
                EmptyState(
                    Icons.Outlined.Straighten, "Sin datos",
                    "Añade la primera medición y aquí verás su evolución.",
                    action = "Añadir", onAction = { editing = 0 },
                )
            } else {
                item {
                    Panel {
                        LineChart(
                            all.map { ChartPoint(it.measuredAt, type.unit.shown(it.value, weight)) },
                            type.label,
                            format = { "${Fmt.num(it, 1)} ${type.unit.symbol(weight)}" },
                        )
                    }
                }
                item { SectionTitle("Historial") }
                items(all, key = { it.id }) { m ->
                    ListRow(
                        type.unit.format(m.value, weight),
                        detail = listOf(Fmt.day(m.measuredAt), m.note).filter { it.isNotBlank() }.joinToString(" · "),
                        trailing = {
                            OverflowMenu(
                                listOf(
                                    MenuItem("Editar", Icons.Outlined.Edit) { editing = m.id },
                                    MenuItem("Eliminar", Icons.Outlined.Delete, danger = true) { deleting = m.id },
                                )
                            )
                        },
                        onClick = { editing = m.id },
                    )
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }

    val id = editing
    if (id != null && all != null) {
        MeasureDialog(type, all.firstOrNull { it.id == id }, weight, { editing = null }) { m ->
            vm.app.scope.launch { vm.app.db.body().upsertMeasure(m) }
        }
    }
    all?.firstOrNull { it.id == deleting }?.let { m ->
        ConfirmDialog(
            "Eliminar medición",
            "Se borrará ${type.unit.format(m.value, weight)} del ${Fmt.day(m.measuredAt)}.",
            "Eliminar",
            { deleting = null },
        ) {
            vm.app.health.forget(m)
            vm.app.scope.launch { vm.app.db.body().deleteMeasure(m) }
        }
    }
}

@Composable
private fun MeasureDialog(
    type: MeasureType,
    measure: BodyMeasure?,
    weight: WeightUnit,
    onDismiss: () -> Unit,
    onSave: (BodyMeasure) -> Unit,
) {
    val initial = measure?.let { Fmt.num(type.unit.shown(it.value, weight)) }.orEmpty()
    var text by rememberSaveable { mutableStateOf(initial) }
    var note by rememberSaveable { mutableStateOf(measure?.note.orEmpty()) }
    var date by rememberSaveable { mutableLongStateOf(measure?.measuredAt ?: System.currentTimeMillis()) }
    // Sin cambios en la cifra se conserva el valor exacto, sin redondeos por la conversión de unidades.
    val value = if (measure != null && text == initial) measure.value else type.unit.stored(text, weight)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (measure == null) "Nueva medición" else "Editar medición") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(type.label, text, { text = it }, suffix = type.unit.symbol(weight), isError = text.isNotBlank() && value == null)
                DateRow("Fecha", date) { date = it }
                OutlinedTextField(note, { note = it }, label = { Text("Nota") })
            }
        },
        confirmButton = {
            TextButton(
                {
                    val v = value ?: return@TextButton
                    val base = measure ?: BodyMeasure(type = type, value = v, measuredAt = date)
                    onSave(base.copy(value = v, measuredAt = date, note = note.trim()))
                    onDismiss()
                },
                enabled = value != null,
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}
