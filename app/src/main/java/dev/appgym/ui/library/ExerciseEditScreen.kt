package dev.appgym.ui.library

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Tracks
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.Force
import dev.appgym.domain.Level
import dev.appgym.domain.Mechanic
import dev.appgym.domain.Muscle
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MuscleBadge
import dev.appgym.ui.components.MuscleMap
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Seam
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.nav.ExerciseEditRoute
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.programs.describe
import dev.appgym.ui.theme.SlantLeftShape
import dev.appgym.ui.theme.SlantRightShape
import dev.appgym.ui.theme.overlapSlantStart
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private const val DRAFT_KEY = "exerciseDraft"

private class ExerciseEditVm(
    val app: App,
    id: Long,
    initialName: String,
    initialMuscle: Muscle?,
    state: SavedStateHandle,
) : ViewModel() {
    var draft by mutableStateOf<Exercise?>(null)

    /** Manda sobre `draft.muscle`, que al crear lleva un valor de relleno hasta que se elige. */
    var muscle by mutableStateOf<Muscle?>(null)
    var photoError by mutableStateOf<String?>(null)

    /** Falso hasta saber cuál era la foto original; antes no se puede guardar. */
    var loaded by mutableStateOf(false)
        private set

    private var originalPhoto: String? = null
    private val copied = mutableListOf<String>()
    private var saved = false

    init {
        // Android puede cerrar el proceso con la cámara delante: el borrador se restaura sin esperar a la base de datos.
        val kept = state.get<Bundle>(DRAFT_KEY)
        val restored = kept?.getString("draft")?.let { Json.decodeFromString<Exercise>(it) }
        if (restored != null) {
            draft = restored
            muscle = kept.getString("muscle")?.let(Muscle::valueOf)
        }
        state.setSavedStateProvider(DRAFT_KEY) {
            Bundle().apply {
                draft?.let { putString("draft", Json.encodeToString(it)) }
                muscle?.let { putString("muscle", it.name) }
            }
        }
        viewModelScope.launch {
            val stored = if (id == 0L) null else app.db.exercises().get(id)
            originalPhoto = stored?.photoPath
            if (restored == null) {
                draft = stored ?: Exercise(name = initialName, muscle = Muscle.CHEST)
                muscle = if (stored != null) stored.muscle else initialMuscle
            } else {
                restored.photoPath?.takeIf { it != originalPhoto }?.let { copied += it }
            }
            loaded = true
        }
    }

    fun pickPhoto(uri: Uri) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { copyExercisePhoto(app, uri) }
            if (path != null) addPhoto(path) else photoError = "No se pudo copiar la foto. Prueba con otra."
        }
    }

    fun addPhoto(path: String) {
        photoError = null
        copied += path
        draft = draft?.copy(photoPath = path)
    }

    suspend fun save(exercise: Exercise): Long {
        val clean = exercise.copy(
            name = exercise.name.trim(), alias = exercise.alias.trim(),
            secondary = exercise.secondary - exercise.muscle, isEdited = true,
        )
        val dao = app.db.exercises()
        val id = if (clean.id == 0L) dao.insert(clean) else clean.id.also { dao.update(clean) }
        saved = true
        (copied + listOfNotNull(originalPhoto)).filter { it != clean.photoPath }.forEach { deleteExercisePhoto(app, it) }
        return id
    }

    /** Si se sale sin guardar, las copias hechas sobran. */
    override fun onCleared() {
        if (!saved) copied.forEach { deleteExercisePhoto(app, it) }
    }
}

/** Campo cuya hoja está abierta. */
private enum class Field { MUSCLE, SECONDARY, MECHANIC, CATEGORY, EQUIPMENT, FORCE, LEVEL, TRACKS }

private enum class Measure(val label: String, val on: (Tracks) -> Boolean) {
    WEIGHT("Peso", { it.weight }),
    REPS("Repeticiones", { it.reps }),
    TIME("Tiempo", { it.time }),
    DISTANCE("Distancia", { it.distance }),
}

@Composable
internal fun ExerciseEditScreen(
    nav: NavController,
    id: Long,
    initialName: String,
    initialMuscle: Muscle?,
    state: SavedStateHandle,
) {
    val vm = appViewModel { ExerciseEditVm(it, id, initialName, initialMuscle, state) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    var open by rememberSaveable { mutableStateOf<Field?>(null) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var capture by rememberSaveable { mutableStateOf<String?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::pickPhoto) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = capture ?: return@rememberLauncherForActivityResult
        capture = null
        if (ok) vm.addPhoto(path) else deleteExercisePhoto(context, path)
    }
    val draft = vm.draft
    val muscle = vm.muscle
    val creating = id == 0L

    fun edit(change: Exercise.() -> Exercise) {
        vm.draft = vm.draft?.run(change)
    }

    fun show(field: Field) {
        focus.clearFocus()
        open = field
    }

    fun takePicture() {
        focus.clearFocus()
        val file = newExercisePhoto(context)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        capture = file.absolutePath
        vm.photoError = null
        try {
            camera.launch(uri)
        } catch (_: ActivityNotFoundException) {
            capture = null
            vm.photoError = "No hay ninguna app de cámara disponible."
        }
    }

    fun save() {
        val exercise = vm.draft ?: return
        val chosen = vm.muscle
        if (exercise.name.isBlank() || chosen == null) {
            tried = true
            focus.clearFocus()
            // Los propios llevan además «También se llama» antes del músculo.
            val missing = when {
                exercise.name.isBlank() -> 0
                exercise.isCustom -> 3
                else -> 2
            }
            scope.launch { list.animateScrollToItem(missing) }
            return
        }
        saving = true
        scope.launch {
            val savedId = vm.save(exercise.copy(muscle = chosen))
            val previous = nav.previousBackStackEntry
            when {
                !creating -> nav.popBackStack()
                previous?.destination?.hasRoute(ExercisePickerRoute::class) == true -> {
                    previous.savedStateHandle[CREATED_KEY] = savedId
                    nav.popBackStack()
                }
                else -> nav.navigate(ExerciseRoute(savedId)) { popUpTo<ExerciseEditRoute> { inclusive = true } }
            }
        }
    }

    Screen(
        if (creating) "Nuevo ejercicio" else "Editar ejercicio",
        onBack = { nav.popBackStack() },
        actions = {
            if (draft != null) FavoriteButton(draft.isFavorite, draft.name.ifBlank { "el ejercicio" }) {
                edit { copy(isFavorite = !isFavorite) }
            }
        },
        bottomBar = {
            InkBar(if (creating) "Crear ejercicio" else "Guardar ejercicio", enabled = vm.loaded && !saving, onClick = ::save)
        },
    ) { padding ->
        if (draft == null) return@Screen Loading()
        // El relleno va fuera de la lista: con contentPadding, el campo con el foco quedaría detrás de la barra al abrir el teclado.
        LazyColumn(Modifier.padding(padding), list, verticalArrangement = Arrangement.spacedBy(Seam)) {
            item {
                TextCell(
                    "Nombre *", draft.name, { edit { copy(name = it) } }, "Sin definir",
                    style = MaterialTheme.typography.headlineMedium,
                    singleLine = true,
                    missing = "Falta el nombre".takeIf { tried && draft.name.isBlank() },
                )
            }
            if (draft.isCustom) item {
                TextCell(
                    "También se llama", draft.alias, { edit { copy(alias = it) } },
                    "Otros nombres para encontrarlo, también en inglés",
                    style = MaterialTheme.typography.bodyLarge,
                    singleLine = true,
                )
            }
            item {
                ImageBlock(
                    draft.photoPath, draft.name.ifBlank { "el ejercicio" }, vm.photoError,
                    onCamera = ::takePicture,
                    onGallery = {
                        focus.clearFocus()
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onRemove = { edit { copy(photoPath = null) } },
                )
            }
            item {
                FieldCell(
                    "Músculo principal *", muscle?.label,
                    missing = "Falta elegirlo".takeIf { tried },
                    onClear = { vm.muscle = null },
                ) { show(Field.MUSCLE) }
            }
            item {
                FieldCell(
                    "Músculos secundarios", draft.secondary.joinToString(", ") { it.label }.ifEmpty { null },
                    maxLines = 3,
                    onClear = { edit { copy(secondary = emptyList()) } },
                ) { show(Field.SECONDARY) }
            }
            item { WorkedMuscles(muscle, draft.secondary) }
            item {
                CellPair(
                    left = { modifier, shape ->
                        FieldCell(
                            "Mecánica", draft.mechanic?.label, modifier, shape,
                            onClear = { edit { copy(mechanic = null) } },
                        ) { show(Field.MECHANIC) }
                    },
                    right = { modifier, shape, start ->
                        FieldCell("Categoría", draft.category.label, modifier, shape, startPadding = start) { show(Field.CATEGORY) }
                    },
                )
            }
            item {
                CellPair(
                    left = { modifier, shape ->
                        FieldCell("Equipo", draft.equipment.label, modifier, shape) { show(Field.EQUIPMENT) }
                    },
                    right = { modifier, shape, start ->
                        FieldCell(
                            "Fuerza", draft.force?.label, modifier, shape, startPadding = start,
                            onClear = { edit { copy(force = null) } },
                        ) { show(Field.FORCE) }
                    },
                )
            }
            item {
                CellPair(
                    left = { modifier, shape ->
                        FieldCell(
                            "Nivel", draft.level?.label, modifier, shape,
                            onClear = { edit { copy(level = null) } },
                        ) { show(Field.LEVEL) }
                    },
                    right = { modifier, shape, start ->
                        FieldCell(
                            "Qué se mide", draft.tracks.describe(), modifier, shape, maxLines = 2, startPadding = start,
                        ) { show(Field.TRACKS) }
                    },
                )
            }
            item {
                TextCell(
                    "Técnica", draft.instructions, { edit { copy(instructions = it) } }, "Un paso por línea",
                    style = MaterialTheme.typography.bodyLarge,
                    minLines = 3,
                )
            }
            item {
                TextCell(
                    "Nota personal", draft.note, { edit { copy(note = it) } }, "Ajuste de la máquina, agarre, sensaciones",
                    style = MaterialTheme.typography.bodyLarge,
                    minLines = 2,
                )
            }
        }
    }

    if (draft == null) return
    val close = { open = null }
    val badge: @Composable (Muscle) -> Unit = { MuscleBadge(it, size = 40.dp) }
    when (open) {
        Field.MUSCLE -> ChoiceSheet("Músculo principal", Muscle.entries, { it.label }, muscle, close, badge) {
            vm.muscle = it
            edit { copy(secondary = secondary - it) }
        }
        Field.SECONDARY -> MultiChoiceSheet(
            "Músculos secundarios", Muscle.entries.filter { it != muscle }, { it.label }, draft.secondary, close, badge,
        ) { edit { copy(secondary = it) } }
        Field.MECHANIC -> ChoiceSheet("Mecánica", Mechanic.entries, { it.label }, draft.mechanic, close) {
            edit { copy(mechanic = it) }
        }
        Field.CATEGORY -> ChoiceSheet("Categoría", Category.entries, { it.label }, draft.category, close) {
            edit { copy(category = it) }
        }
        Field.EQUIPMENT -> ChoiceSheet("Equipo", Equipment.entries, { it.label }, draft.equipment, close) {
            edit { copy(equipment = it) }
        }
        Field.FORCE -> ChoiceSheet("Fuerza", Force.entries, { it.label }, draft.force, close) { edit { copy(force = it) } }
        Field.LEVEL -> ChoiceSheet("Nivel", Level.entries, { it.label }, draft.level, close) { edit { copy(level = it) } }
        Field.TRACKS -> MultiChoiceSheet(
            "Qué se mide", Measure.entries, { it.label }, Measure.entries.filter { it.on(draft.tracks) }, close,
            allowEmpty = false,
        ) { picked ->
            edit { copy(tracks = Tracks(Measure.WEIGHT in picked, Measure.REPS in picked, Measure.TIME in picked, Measure.DISTANCE in picked)) }
        }
        null -> {}
    }
}

/** Aparte para que no se redibuje al escribir en los demás campos. */
@Composable
private fun WorkedMuscles(muscle: Muscle?, secondary: List<Muscle>) {
    val load = remember(muscle, secondary) { secondary.associateWith { 0.45f } + listOfNotNull(muscle).associateWith { 1f } }
    Panel(padding = PaddingValues(start = Gutter, top = 12.dp, end = Gutter, bottom = 16.dp)) {
        FieldLabel("Músculos que trabaja")
        MuscleMap(load, Modifier.padding(top = 10.dp).widthIn(max = 320.dp).align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun ImageBlock(
    path: String?,
    name: String,
    error: String?,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(start = Gutter), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = if (path == null) 12.dp else 0.dp)) { FieldLabel("Imagen") }
            if (path != null) IconButton(onRemove, Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Close, "Quitar foto", Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            }
        }
        if (path != null) ExercisePhoto(path, name)
        if (error != null) Text(
            error,
            Modifier.padding(start = Gutter, top = if (path == null) 0.dp else 12.dp, end = Gutter, bottom = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
        )
        Row(Modifier.fillMaxWidth().padding(top = if (path == null) 0.dp else Seam).height(52.dp), Arrangement.spacedBy(Seam)) {
            ImageSource(Icons.Outlined.PhotoCamera, "Cámara", SlantRightShape(0.20f), Modifier.weight(1f), onCamera)
            ImageSource(Icons.Outlined.PhotoLibrary, "Galería", SlantLeftShape(0.20f), Modifier.weight(1f).overlapSlantStart(10.dp), onGallery)
        }
    }
}

@Composable
private fun ImageSource(icon: ImageVector, text: String, shape: Shape, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxHeight().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

/** Dos celdas de la misma altura partidas en diagonal; [right] recibe además su margen inicial. */
@Composable
private fun CellPair(
    left: @Composable (Modifier, Shape) -> Unit,
    right: @Composable (Modifier, Shape, Dp) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Seam)) {
        left(Modifier.weight(1f).fillMaxHeight(), SlantRightShape(0.20f))
        right(Modifier.weight(1f).overlapSlantStart(13.dp).fillMaxHeight(), SlantLeftShape(0.20f), Gutter + 8.dp)
    }
}
