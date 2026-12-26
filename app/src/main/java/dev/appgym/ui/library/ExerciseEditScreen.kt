package dev.appgym.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.Muscle
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.nav.ExerciseEditRoute
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.programs.describe
import dev.appgym.ui.workout.TracksDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class ExerciseEditVm(val app: App, id: Long, initialName: String, initialMuscle: Muscle?) : ViewModel() {
    var draft by mutableStateOf<Exercise?>(null)
    var photoFailed by mutableStateOf(false)
        private set

    private var originalPhoto: String? = null
    private val copied = mutableListOf<String>()
    private var saved = false

    init {
        viewModelScope.launch {
            val stored = if (id == 0L) null else app.db.exercises().get(id)
            originalPhoto = stored?.photoPath
            draft = stored ?: Exercise(name = initialName, muscle = initialMuscle ?: Muscle.CHEST)
        }
    }

    fun pickPhoto(uri: Uri) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { copyExercisePhoto(app, uri) }
            photoFailed = path == null
            if (path != null) {
                copied += path
                draft = draft?.copy(photoPath = path)
            }
        }
    }

    suspend fun save(exercise: Exercise): Long {
        val clean = exercise.copy(name = exercise.name.trim(), secondary = exercise.secondary - exercise.muscle, isEdited = true)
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

@Composable
internal fun ExerciseEditScreen(nav: NavController, id: Long, initialName: String, initialMuscle: Muscle?) {
    val vm = appViewModel { ExerciseEditVm(it, id, initialName, initialMuscle) }
    val scope = rememberCoroutineScope()
    var editingTracks by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::pickPhoto) }
    val draft = vm.draft
    val creating = id == 0L

    fun save(exercise: Exercise) {
        saving = true
        scope.launch {
            val savedId = vm.save(exercise)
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
        bottomBar = {
            Button(
                { draft?.let(::save) },
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
                enabled = draft != null && draft.name.isNotBlank() && !saving,
            ) { Text(if (creating) "Crear ejercicio" else "Guardar ejercicio") }
        },
    ) { padding ->
        if (draft == null) return@Screen Loading()
        val field = Modifier.fillMaxWidth().padding(horizontal = Gutter)
        val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(
                    draft.name, { vm.draft = draft.copy(name = it) }, field,
                    label = { Text("Nombre") }, singleLine = true, keyboardOptions = words,
                )
            }
            item {
                Panel(padding = PaddingValues(0.dp)) {
                    ChoiceRow("Músculo principal", draft.muscle, Muscle.entries, { it.label }) { vm.draft = draft.copy(muscle = it) }
                    ChoiceRow("Equipo", draft.equipment, Equipment.entries, { it.label }) { vm.draft = draft.copy(equipment = it) }
                    ChoiceRow("Categoría", draft.category, Category.entries, { it.label }) { vm.draft = draft.copy(category = it) }
                    ListRow("Qué se mide", detail = draft.tracks.describe(), onClick = { editingTracks = true })
                }
            }
            item { SectionTitle("Músculos secundarios") }
            item {
                FlowRow(field, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Muscle.entries.filter { it != draft.muscle }.forEach { muscle ->
                        val on = muscle in draft.secondary
                        FilterChip(
                            on,
                            { vm.draft = draft.copy(secondary = if (on) draft.secondary - muscle else draft.secondary + muscle) },
                            { Text(muscle.label) },
                        )
                    }
                }
            }
            item { SectionTitle("Técnica") }
            item {
                OutlinedTextField(
                    draft.instructions, { vm.draft = draft.copy(instructions = it) }, field,
                    label = { Text("Cómo se hace") }, supportingText = { Text("Un paso por línea") },
                    minLines = 4, keyboardOptions = words,
                )
            }
            item { SectionTitle("Foto") }
            draft.photoPath?.let { item { ExercisePhoto(it, draft.name) } }
            item {
                Row(field.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text(if (draft.photoPath == null) "Elegir foto" else "Cambiar foto")
                    }
                    if (draft.photoPath != null) TextButton({ vm.draft = draft.copy(photoPath = null) }) { Text("Quitar foto") }
                }
                if (vm.photoFailed) Text(
                    "No se pudo copiar la foto. Prueba con otra.", field,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (editingTracks && draft != null) TracksDialog(draft.tracks, { editingTracks = false }) { vm.draft = draft.copy(tracks = it) }
}

@Composable
private fun <T> ChoiceRow(title: String, value: T, options: List<T>, label: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ListRow(title, detail = label(value), trailing = { Icon(Icons.Outlined.ArrowDropDown, null) }, onClick = { open = true })
        OptionMenu(open, { open = false }, options, label, { it?.let(onPick) })
    }
}
