package dev.appgym.ui.body

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import dev.appgym.App
import dev.appgym.data.db.BodyMeasure
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureType
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.closestByDate
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.ChartPoint
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.LineChart
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appFieldColors
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.PhotosRoute
import kotlinx.coroutines.launch
import kotlin.math.abs

private class MeasureVm(val app: App, type: MeasureType) : ViewModel() {
    val history = app.db.body().measuresOf(type).state(null)
    val photos = app.db.body().photos().state(null)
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
    val bodyWeight = type == MeasureType.BODY_WEIGHT
    val photos by vm.photos.collectAsStateWithLifecycle()
    // Cada foto va con su pesada más cercana.
    val photosByMeasure = remember(all, photos) {
        if (!bodyWeight) emptyMap()
        else photos.orEmpty().groupBy { photo -> closestByDate(all.orEmpty(), photo.takenAt) { it.measuredAt }?.id }
    }

    Screen(
        type.label,
        onBack = { nav.popBackStack() },
        bottomBar = if (all.isNullOrEmpty()) null else ({
            InkButton("Añadir", { editing = 0 }, Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp))
        }),
    ) { padding ->
        if (all == null) return@Screen Loading(Modifier.padding(padding))
        LazyColumn(contentPadding = padding) {
            if (all.isEmpty()) item {
                EmptyState(
                    Icons.Outlined.Straighten, "Sin datos",
                    "Añade la primera medición y aquí verás su evolución.",
                    action = "Añadir", onAction = { editing = 0 },
                )
            } else {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp)) {
                        val last = all.first()
                        BigNumber(Fmt.num(type.unit.shown(last.value, weight), 1), unit = type.unit.symbol(weight))
                        Text(Fmt.day(last.measuredAt), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall)
                    }
                    LineChart(
                        all.map { ChartPoint(it.measuredAt, type.unit.shown(it.value, weight)) },
                        type.label,
                        zone = true,
                        format = { "${Fmt.num(it, 1)} ${type.unit.symbol(weight)}" },
                    )
                }
                item { SectionTitle("Historial") }
                items(all, key = { it.id }) { m ->
                    val photo = photosByMeasure[m.id]?.minByOrNull { abs(it.takenAt - m.measuredAt) }
                    MeasureRow(
                        value = type.unit.format(m.value, weight),
                        date = Fmt.day(m.measuredAt),
                        note = m.note,
                        leading = photo?.let { { PhotoThumb(it.fileName) { nav.navigate(PhotosRoute(show = it.id)) } } },
                        menu = listOfNotNull(
                            MenuItem("Editar", Icons.Outlined.Edit) { editing = m.id },
                            MenuItem("Añadir foto", Icons.Outlined.AddAPhoto) { nav.navigate(PhotosRoute(addAt = m.measuredAt)) }
                                .takeIf { bodyWeight },
                            MenuItem("Eliminar", Icons.Outlined.Delete, danger = true) { deleting = m.id },
                        ),
                        onClick = { editing = m.id },
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    val id = editing
    if (id != null && all != null) {
        val measure = all.firstOrNull { it.id == id }
        val addPhoto: (Long) -> Unit = { nav.navigate(PhotosRoute(addAt = it)) }
        MeasureDialog(type, measure, weight, { editing = null }, addPhoto.takeIf { bodyWeight && measure == null }) { m ->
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
private fun MeasureRow(
    value: String,
    date: String,
    note: String,
    leading: (@Composable () -> Unit)?,
    menu: List<MenuItem>,
    onClick: () -> Unit,
) {
    ListRow(
        date,
        detail = note,
        leading = leading,
        trailing = {
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            OverflowMenu(menu)
        },
        onClick = onClick,
    )
}

@Composable
private fun PhotoThumb(fileName: String, onClick: () -> Unit) {
    val context = LocalContext.current
    Box(Modifier.size(64.dp).clickable(onClick = onClick)) {
        AsyncImage(remember(fileName) { photoFile(context, fileName) }, "Ver foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun MeasureDialog(
    type: MeasureType,
    measure: BodyMeasure?,
    weight: WeightUnit,
    onDismiss: () -> Unit,
    onAddPhoto: ((Long) -> Unit)?,
    onSave: (BodyMeasure) -> Unit,
) {
    val initial = measure?.let { Fmt.num(type.unit.shown(it.value, weight)) }.orEmpty()
    var text by rememberSaveable { mutableStateOf(initial) }
    var note by rememberSaveable { mutableStateOf(measure?.note.orEmpty()) }
    var date by rememberSaveable { mutableLongStateOf(measure?.measuredAt ?: System.currentTimeMillis()) }
    // Sin cambios en la cifra se conserva el valor exacto, sin redondeos por la conversión de unidades.
    val value = if (measure != null && text == initial) measure.value else type.unit.stored(text, weight)

    fun save() {
        val v = value ?: return
        val base = measure ?: BodyMeasure(type = type, value = v, measuredAt = date)
        onSave(base.copy(value = v, measuredAt = date, note = note.trim()))
        onDismiss()
    }

    AppDialog(
        onDismissRequest = onDismiss,
        title = if (measure == null) "Nueva medición" else "Editar medición",
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(type.label, text, { text = it }, suffix = type.unit.symbol(weight), isError = text.isNotBlank() && value == null)
                DateRow("Fecha", date) { date = it }
                OutlinedTextField(note, { note = it }, label = { Text("Nota") }, colors = appFieldColors())
                if (onAddPhoto != null) GhostButton(
                    "Guardar y añadir foto",
                    {
                        save()
                        onAddPhoto(date)
                    },
                    Modifier.fillMaxWidth(),
                    enabled = value != null,
                )
            }
        },
        confirmButton = { TextButton(::save, enabled = value != null) { Text("Guardar") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}
