package dev.appgym.ui.body

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import dev.appgym.App
import dev.appgym.data.db.BodyMeasure
import dev.appgym.data.db.BodyPhoto
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureType
import dev.appgym.domain.MeasureUnit
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.closestByDate
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.AppMenu
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Subscreen
import dev.appgym.ui.components.appFieldColors
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.abs
import kotlin.math.round

private class PhotosVm(val app: App) : ViewModel() {
    val photos = app.db.body().photos().state(null)
    val weights = app.db.body().measuresOf(MeasureType.BODY_WEIGHT).state(null)
}

internal fun photoFile(context: Context, name: String) = File(File(context.filesDir, "photos").apply { mkdirs() }, name)

private fun newPhotoName() = "${UUID.randomUUID()}.jpg"

/** Copia la imagen elegida a la carpeta de la app; null si no se puede leer. */
private suspend fun import(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    val name = newPhotoName()
    val file = photoFile(context, name)
    runCatching {
        context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        name
    }.getOrElse {
        file.delete()
        null
    }
}

/** Lo que se abre sobre la cuadrícula, con los datos que pinta: así los conserva mientras sale. */
private sealed interface Layer {
    data class Viewing(val photos: List<BodyPhoto>, val index: Int) : Layer
    data class Comparing(val before: BodyPhoto, val after: BodyPhoto) : Layer
}

/** Si la pesada es de otro día lleva su fecha, para no hacerla pasar por la del día de la foto. */
private fun weightLabel(weighIn: BodyMeasure, takenAt: Long, unit: WeightUnit): String {
    val value = MeasureUnit.WEIGHT.format(weighIn.value, unit)
    val date = Fmt.localDate(weighIn.measuredAt)
    val taken = Fmt.localDate(takenAt)
    if (date == taken) return value
    return "$value (${Fmt.date(weighIn.measuredAt, if (date.year == taken.year) "d MMM" else "d MMM yyyy")})"
}

/** Las poses de las fotos, las tres habituales primero; vacía es «sin pose». */
private fun posesOf(photos: List<BodyPhoto>): List<String> =
    photos.map { it.pose }.distinct().sortedBy { pose -> poses.indexOf(pose).takeIf { it >= 0 } ?: if (pose.isBlank()) 4 else 3 }

private fun apart(before: Long, after: Long): String {
    val days = ChronoUnit.DAYS.between(Fmt.localDate(before), Fmt.localDate(after))
    return when {
        days == 0L -> "el mismo día"
        days == 1L -> "en un día"
        days < 14 -> "en $days días"
        else -> "en ${(days + 3) / 7} semanas"
    }
}

/** Después − antes, con las cifras ya redondeadas para que cuadre con lo que se ve. */
private fun weightChange(before: BodyMeasure, after: BodyMeasure, unit: WeightUnit): String {
    fun shown(m: BodyMeasure) = round(MeasureUnit.WEIGHT.shown(m.value, unit) * 10) / 10
    val change = round((shown(after) - shown(before)) * 10) / 10
    if (change == 0.0) return "Mismo peso"
    return (if (change > 0) "+" else "−") + "${Fmt.num(abs(change), 1)} ${unit.label}"
}

@Composable
fun PhotosScreen(nav: NavController, addAt: Long, show: Long) {
    val vm = appViewModel { PhotosVm(it) }
    val photos by vm.photos.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    val unit = settings.weightUnit
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var viewing by rememberSaveable { mutableStateOf(show.takeIf { it != 0L }) }
    var menu by rememberSaveable { mutableStateOf(addAt != 0L) }
    // Fecha de la primera foto cuando se llega desde un peso; 0 = ahora.
    var newDate by rememberSaveable { mutableLongStateOf(addAt) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var comparing by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var chosenPose by rememberSaveable { mutableStateOf<String?>(null) }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            pending = import(context, uri)
            if (pending == null) error = "No se ha podido leer esa imagen."
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = capture ?: return@rememberLauncherForActivityResult
        capture = null
        if (ok) pending = name else photoFile(context, name).delete()
    }
    fun pickFromGallery() = gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    fun takePicture() {
        val name = newPhotoName()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", photoFile(context, name))
        capture = name
        try {
            camera.launch(uri)
        } catch (_: ActivityNotFoundException) {
            capture = null
            error = "No hay ninguna app de cámara disponible."
        }
    }

    pending?.let { name ->
        PhotoDialog(
            photo = null,
            initialDate = newDate.takeIf { it != 0L } ?: System.currentTimeMillis(),
            onDismiss = {
                photoFile(context, name).delete()
                pending = null
                newDate = 0
            },
        ) { takenAt, pose, note ->
            vm.app.scope.launch {
                vm.app.db.body().upsertPhoto(BodyPhoto(fileName = name, takenAt = takenAt, pose = pose, note = note))
            }
            pending = null
            newDate = 0
            chosenPose = pose
        }
    }
    error?.let { message ->
        AppDialog(
            onDismissRequest = { error = null },
            title = null,
            text = { Text(message) },
            confirmButton = { TextButton({ error = null }) { Text("Aceptar") } },
        )
    }

    fun weighIn(photo: BodyPhoto) = closestByDate(weights.orEmpty(), photo.takenAt) { it.measuredAt }
    fun label(photo: BodyPhoto) = weighIn(photo)?.let { weightLabel(it, photo.takenAt, unit) }
    fun change(before: BodyPhoto, after: BodyPhoto): String? {
        val from = weighIn(before) ?: return null
        val to = weighIn(after) ?: return null
        return if (from.id == to.id) null else weightChange(from, to, unit)
    }

    val all = photos
    val viewed = all?.indexOfFirst { it.id == viewing } ?: -1
    val pair = all.orEmpty().filter { it.id in picked }.sortedBy { it.takenAt }
    val layer = when {
        all != null && viewed >= 0 -> Layer.Viewing(all, viewed)
        comparing && pair.size == 2 -> Layer.Comparing(pair[0], pair[1])
        else -> null
    }

    fun stopComparing() {
        comparing = false
        picked = emptyList()
    }
    fun close() {
        if (layer is Layer.Viewing) viewing = null else stopComparing()
    }
    BackHandler(comparing && layer == null, ::stopComparing)

    Subscreen(
        layer,
        onClose = ::close,
        content = { shown ->
            when (shown) {
                is Layer.Viewing -> Viewer(
                    shown.photos, shown.index,
                    weight = ::label,
                    onClose = { viewing = null },
                    onShow = { viewing = it },
                    onEdit = { editing = it },
                    onDelete = { photo ->
                        viewing = null
                        vm.app.scope.launch {
                            vm.app.db.body().deletePhoto(photo)
                            withContext(Dispatchers.IO) { photoFile(context, photo.fileName).delete() }
                        }
                    },
                )
                is Layer.Comparing -> Comparison(
                    shown.before, shown.after,
                    change = change(shown.before, shown.after),
                    weight = ::label,
                    onClose = ::stopComparing,
                )
            }
        },
        // Deslizar en el visor cambia el valor, no la pantalla.
        key = { it.javaClass },
    ) {
        Screen(
            "Fotos",
            onBack = { nav.popBackStack() },
            subtitle = if (comparing) "Elige dos fotos para comparar" else null,
            actions = {
                if (comparing) IconButton(::stopComparing) { Icon(Icons.Outlined.Close, "Cancelar comparación") }
            },
            bottomBar = if (all == null || comparing) null else ({
                val canCompare = all.size > 1
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AddPhotoButton(
                        if (canCompare) "Añadir" else "Añadir foto",
                        open = menu,
                        onOpen = {
                            newDate = 0
                            menu = true
                        },
                        onClose = { menu = false },
                        ::takePicture, ::pickFromGallery,
                        Modifier.weight(1f),
                    )
                    if (canCompare) GhostButton("Comparar", { comparing = true }, Modifier.weight(1f))
                }
            }),
        ) { padding ->
            if (all == null) return@Screen Loading(Modifier.padding(padding))
            if (all.isEmpty()) {
                EmptyState(
                    Icons.Outlined.PhotoLibrary, "Aún no hay fotos",
                    "Haz una foto o elige una de la galería. Repite la misma pose cada pocas semanas.",
                    Modifier.padding(padding),
                )
                return@Screen
            }
            val options = posesOf(all)
            val pose = chosenPose?.takeIf { it in options } ?: all.first().pose
            val shown = all.filter { it.pose == pose }
            // Las dos últimas de la pose van juntas y en grande; el resto, en la rejilla.
            val latest = shown.take(2)
            fun tap(photo: BodyPhoto) {
                if (!comparing) viewing = photo.id
                else picked = if (photo.id in picked) picked - photo.id else picked + photo.id
            }
            LazyVerticalGrid(
                GridCells.Adaptive(108.dp),
                Modifier.fillMaxSize(),
                contentPadding = padding,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "poses", span = { GridItemSpan(maxLineSpan) }) { PoseSelector(options, pose) { chosenPose = it } }
                item(key = "latest", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            latest.forEach { photo ->
                                Tile(photo, label(photo), photo.id in picked, Modifier.weight(1f)) { tap(photo) }
                            }
                            if (latest.size == 1) Spacer(Modifier.weight(1f))
                        }
                        if (latest.size == 2) change(latest[1], latest[0])?.let {
                            Change(it, "entre las dos fotos, ${apart(latest[1].takenAt, latest[0].takenAt)}")
                        }
                    }
                }
                items(shown.drop(2), key = { it.id }) { photo ->
                    Tile(photo, label(photo), photo.id in picked) { tap(photo) }
                }
            }
        }
    }
    if (layer is Layer.Viewing) all?.firstOrNull { it.id == editing }?.let { photo ->
        PhotoDialog(photo, photo.takenAt, onDismiss = { editing = null }) { takenAt, pose, note ->
            vm.app.scope.launch { vm.app.db.body().upsertPhoto(photo.copy(takenAt = takenAt, pose = pose, note = note)) }
            editing = null
        }
    }
}

@Composable
private fun AddPhotoButton(
    text: String, open: Boolean, onOpen: () -> Unit, onClose: () -> Unit, onCamera: () -> Unit, onGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        InkButton(text, onOpen, Modifier.fillMaxWidth())
        AppMenu(open, onClose) {
            DropdownMenuItem(
                text = { Text("Hacer foto") },
                leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                onClick = { onClose(); onCamera() },
            )
            DropdownMenuItem(
                text = { Text("Elegir de la galería") },
                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                onClick = { onClose(); onGallery() },
            )
        }
    }
}

/** Las poses repartidas a lo ancho; con muchas, en una fila que se desplaza. */
@Composable
private fun PoseSelector(options: List<String>, selected: String, onPick: (String) -> Unit) {
    fun name(pose: String) = pose.ifBlank { "Sin pose" }
    if (options.size > 3) return ChipRow(options, { it == selected }, ::name, onPick, Modifier.padding(bottom = 8.dp))
    val gym = MaterialTheme.gym
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { pose ->
            val on = pose == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .then(if (on) Modifier.background(gym.ink) else Modifier.border(1.dp, line))
                    .selectable(on, role = Role.Tab) { onPick(pose) },
                Alignment.Center,
            ) {
                Text(
                    name(pose), Modifier.padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (on) gym.onInk else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** La diferencia de peso entre dos fotos. */
@Composable
private fun Change(value: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 14.dp)) {
        Text(value, style = MaterialTheme.typography.headlineLarge)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun describe(photo: BodyPhoto) = listOf("Foto", photo.pose, Fmt.day(photo.takenAt)).filter { it.isNotBlank() }.joinToString(", ")

/** Una foto con su fecha y su peso debajo. */
@Composable
private fun Tile(photo: BodyPhoto, weight: String?, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val gym = MaterialTheme.gym
    Column(modifier.clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f)) {
            AsyncImage(photoFile(context, photo.fileName), describe(photo), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (selected) {
                Box(Modifier.fillMaxSize().border(3.dp, gym.ink))
                Box(Modifier.align(Alignment.TopEnd).size(28.dp).background(gym.ink), Alignment.Center) {
                    Icon(Icons.Outlined.Check, "Elegida", Modifier.size(20.dp), tint = gym.onInk)
                }
            }
        }
        Caption(photo, weight)
    }
}

@Composable
private fun Caption(photo: BodyPhoto, weight: String?) {
    Column(Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)) {
        Text(Fmt.day(photo.takenAt), style = MaterialTheme.typography.titleSmall)
        if (weight != null) Text(weight, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Viewer(
    photos: List<BodyPhoto>,
    index: Int,
    weight: (BodyPhoto) -> String?,
    onClose: () -> Unit,
    onShow: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (BodyPhoto) -> Unit,
) {
    val context = LocalContext.current
    val pager = rememberPagerState(index) { photos.size }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val photo = photos[pager.currentPage.coerceIn(photos.indices)]
    LaunchedEffect(pager.settledPage) { photos.getOrNull(pager.settledPage)?.let { onShow(it.id) } }

    Screen(
        Fmt.day(photo.takenAt),
        onBack = onClose,
        subtitle = listOfNotNull(photo.pose, weight(photo)).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { null },
        actions = {
            IconButton({ onEdit(photo.id) }) { Icon(Icons.Outlined.Edit, "Editar datos") }
            IconButton({ confirm = true }) { Icon(Icons.Outlined.Delete, "Eliminar foto") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            HorizontalPager(pager, Modifier.weight(1f), key = { photos[it].id }) { page ->
                AsyncImage(
                    photoFile(context, photos[page].fileName), describe(photos[page]),
                    Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                )
            }
            if (photo.note.isNotBlank()) Text(photo.note, Modifier.padding(Gutter), style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (confirm) ConfirmDialog("Eliminar foto", "Se borrará de la app. No se puede deshacer.", "Eliminar", { confirm = false }) {
        onDelete(photo)
    }
}

@Composable
private fun Comparison(
    before: BodyPhoto,
    after: BodyPhoto,
    change: String?,
    weight: (BodyPhoto) -> String?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    Screen("Comparación", onBack = onClose) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(before, after).forEach { photo ->
                    Column(Modifier.weight(1f)) {
                        AsyncImage(
                            photoFile(context, photo.fileName), describe(photo),
                            Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit,
                        )
                        Caption(photo, listOfNotNull(weight(photo), photo.pose.ifBlank { null }).joinToString("\n").ifEmpty { null })
                    }
                }
            }
            if (change != null) Change(change, "entre las dos fotos, ${apart(before.takenAt, after.takenAt)}")
        }
    }
}

private val poses = listOf("Frente", "Perfil", "Espalda")

@Composable
private fun PhotoDialog(photo: BodyPhoto?, initialDate: Long, onDismiss: () -> Unit, onSave: (Long, String, String) -> Unit) {
    var pose by rememberSaveable { mutableStateOf(photo?.pose ?: poses.first()) }
    var note by rememberSaveable { mutableStateOf(photo?.note.orEmpty()) }
    var date by rememberSaveable { mutableLongStateOf(initialDate) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = if (photo == null) "Nueva foto" else "Datos de la foto",
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipRow(poses, { it == pose }, { it }, { pose = it })
                OutlinedTextField(pose, { pose = it }, label = { Text("Pose") }, singleLine = true, colors = appFieldColors())
                DateRow("Fecha", date) { date = it }
                OutlinedTextField(note, { note = it }, label = { Text("Nota") }, colors = appFieldColors())
            }
        },
        confirmButton = { TextButton({ onSave(date, pose.trim(), note.trim()) }) { Text("Guardar") } },
        dismissButton = { TextButton(onDismiss) { Text(if (photo == null) "Descartar" else "Cancelar") } },
    )
}
