package dev.appgym.ui.library

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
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
import dev.appgym.ui.components.AppChip
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.figure.MuscleBadge
import dev.appgym.ui.figure.MuscleRoles
import dev.appgym.ui.nav.ExerciseEditRoute
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.nav.ExerciseRoute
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
private enum class Field { SECONDARY, MECHANIC, CATEGORY, EQUIPMENT, FORCE, LEVEL }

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
                exercise.isCustom -> 2
                else -> 1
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
        LazyColumn(Modifier.padding(padding), list) {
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
                SectionTitle("Músculo principal *")
                ChipFlow(Muscle.entries, { it.label }, { it == muscle }) { picked ->
                    focus.clearFocus()
                    // Tocar el elegido lo quita.
                    vm.muscle = picked.takeIf { it != muscle }
                    edit { copy(secondary = secondary - picked) }
                }
                if (tried && muscle == null) Text(
                    "Falta elegirlo",
                    Modifier.padding(horizontal = Gutter, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            item {
                FieldCell(
                    "Músculos secundarios", draft.secondary.joinToString(", ") { it.label }.ifEmpty { null },
                    Modifier.padding(top = 8.dp),
                    maxLines = 3,
                    onClear = { edit { copy(secondary = emptyList()) } },
                ) { show(Field.SECONDARY) }
            }
            item { WorkedMuscles(muscle, draft.secondary) }
            item {
                SectionTitle("Qué se mide")
                val measured = Measure.entries.filter { it.on(draft.tracks) }
                ChipFlow(Measure.entries, { it.label }, { it in measured }) { picked ->
                    focus.clearFocus()
                    val next = if (picked in measured) measured - picked else measured + picked
                    // Algo tiene que medirse.
                    if (next.isNotEmpty()) edit {
                        copy(tracks = Tracks(Measure.WEIGHT in next, Measure.REPS in next, Measure.TIME in next, Measure.DISTANCE in next))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            item { FieldCell("Equipo", draft.equipment.label) { show(Field.EQUIPMENT) } }
            item {
                FieldCell("Mecánica", draft.mechanic?.label, onClear = { edit { copy(mechanic = null) } }) { show(Field.MECHANIC) }
            }
            item { FieldCell("Nivel", draft.level?.label, onClear = { edit { copy(level = null) } }) { show(Field.LEVEL) } }
            item { FieldCell("Fuerza", draft.force?.label, onClear = { edit { copy(force = null) } }) { show(Field.FORCE) } }
            item { FieldCell("Categoría", draft.category.label) { show(Field.CATEGORY) } }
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
        null -> {}
    }
}

/** Todas las opciones a la vista, en varias filas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipFlow(options: List<T>, label: (T) -> String, isSelected: (T) -> Boolean, onClick: (T) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { AppChip(isSelected(it), { onClick(it) }, label(it)) }
    }
}

/** Aparte para que no se redibuje al escribir en los demás campos. */
@Composable
private fun WorkedMuscles(muscle: Muscle?, secondary: List<Muscle>) {
    if (muscle == null) return
    Column(Modifier.fillMaxWidth().ruleBottom(MaterialTheme.colorScheme.outlineVariant).padding(top = 12.dp, bottom = 16.dp)) {
        Box(Modifier.padding(horizontal = Gutter)) { FieldLabel("Músculos que trabaja") }
        MuscleRoles(muscle, secondary)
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
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        SectionTitle(
            "Imagen",
            trailing = if (path == null) null else {
                {
                    IconButton(onRemove, Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, "Quitar foto", Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                    }
                }
            },
        )
        if (path != null) ExercisePhoto(path, name)
        if (error != null) Text(
            error,
            Modifier.padding(start = Gutter, top = if (path == null) 0.dp else 12.dp, end = Gutter),
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GhostButton("Cámara", onCamera, Modifier.weight(1f), small = true)
            GhostButton("Galería", onGallery, Modifier.weight(1f), small = true)
        }
    }
}
