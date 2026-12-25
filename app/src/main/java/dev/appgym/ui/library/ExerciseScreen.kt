package dev.appgym.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.SetRow
import dev.appgym.data.repo.AppSettings
import dev.appgym.domain.Fmt
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.MuscleMap
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExerciseEditRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.workout.noPadding
import dev.appgym.ui.workout.pastSessions
import dev.appgym.ui.workout.weightStepKg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private class ExerciseVm(val app: App, id: Long) : ViewModel() {
    val exercise = app.db.exercises().observe(id).state(null)
    val sessions = app.db.workouts().setRowsOf(id).map(::pastSessions).flowOn(Dispatchers.Default).state(null)
}

@Composable
internal fun ExerciseScreen(nav: NavController, id: Long) {
    val vm = appViewModel { ExerciseVm(it, id) }
    val current by vm.exercise.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    /** Veces usado; distinto de null = pidiendo confirmación para eliminar. */
    var deleting by rememberSaveable { mutableStateOf<Int?>(null) }

    val exercise = current ?: return Screen("Ejercicio", onBack = { nav.popBackStack() }) { Loading() }
    val app = vm.app
    val dao = app.db.exercises()
    fun update(updated: Exercise) = app.scope.launch { dao.update(updated) }

    Screen(
        exercise.name,
        onBack = { nav.popBackStack() },
        subtitle = exercise.nameEn?.takeIf { it.isNotBlank() && it != exercise.name },
        actions = {
            FavoriteButton(exercise.isFavorite, exercise.name) { toggleFavorite(app, id) }
            OverflowMenu(buildList {
                add(MenuItem("Editar", Icons.Outlined.Edit) { nav.navigate(ExerciseEditRoute(id)) })
                add(
                    MenuItem(
                        if (exercise.isArchived) "Desarchivar" else "Archivar",
                        if (exercise.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                    ) { update(exercise.copy(isArchived = !exercise.isArchived)) }
                )
                if (exercise.isCustom) add(MenuItem("Eliminar", Icons.Outlined.Delete, danger = true) {
                    scope.launch { deleting = dao.usage(id) }
                })
            })
        },
        bottomBar = {
            Button(
                { nav.navigate(ExerciseStatsRoute(id)) },
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
            ) { Text("Resultados") }
        },
    ) { padding ->
        val steps = remember(exercise.instructions) { exercise.instructions.split('\n').map { it.trim() }.filter { it.isNotEmpty() } }
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (exercise.isArchived) item { Tag("Archivado", modifier = Modifier.padding(horizontal = Gutter)) }
            exercise.photoPath?.let { item { ExercisePhoto(it, exercise.name) } }
            item { Muscles(exercise) }
            item { SectionTitle("Ficha") }
            item { Facts(exercise) }
            if (exercise.tracks.weight) item {
                WeightStepPanel(exercise.weightStepKg, sessions, settings) { app.scope.launch { dao.setWeightStep(id, it) } }
            }
            if (steps.isNotEmpty()) item { SectionTitle("Técnica") }
            itemsIndexed(steps) { i, step ->
                Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${i + 1}", Modifier.widthIn(min = 20.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(step, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item { SectionTitle("Nota personal") }
            item {
                var note by remember(exercise.id) { mutableStateOf(exercise.note) }
                NoteField(
                    note,
                    { note = it; update(exercise.copy(note = note)) },
                    "Ajuste de la máquina, agarre, sensaciones",
                    Modifier.padding(horizontal = Gutter).padding(bottom = 16.dp),
                )
            }
        }
    }

    deleting?.let { uses ->
        ConfirmDialog(
            "Eliminar ejercicio",
            if (uses == 0) "Desaparecerá también de las rutinas que lo incluyan. No se puede deshacer."
            else "Aparece $uses ${if (uses == 1) "vez" else "veces"} en tus entrenos y se borrarán esas series. " +
                "Para conservar el historial, mejor archívalo.",
            "Eliminar",
            { deleting = null },
        ) {
            val context = app.applicationContext
            app.scope.launch {
                dao.delete(exercise)
                exercise.photoPath?.let { deleteExercisePhoto(context, it) }
            }
            nav.popBackStack()
        }
    }
}

private val weightSteps = listOf(0.5, 1.0, 1.25, 2.0, 2.5, 4.0, 5.0, 10.0, 20.0)

/** [onPick] recibe kg; null = automático. */
@Composable
private fun WeightStepPanel(own: Double?, sessions: List<List<SetRow>>?, settings: AppSettings, onPick: (Double?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val unit = settings.weightUnit
    val automatic = remember(sessions, settings) { sessions?.let { weightStepKg(null, it, settings) } }
    val value = when {
        own != null -> Fmt.weight(own, unit)
        automatic != null -> "Automático (${Fmt.weight(automatic, unit)})"
        else -> "Automático"
    }
    Panel(padding = noPadding) {
        ListRow(
            "Salto de peso",
            detail = "Para las sugerencias y los botones − y +",
            trailing = {
                Box {
                    Text(value, style = MaterialTheme.typography.titleSmall)
                    OptionMenu(
                        open, { open = false }, weightSteps, { "${Fmt.num(it)} ${unit.label}" },
                        { picked -> onPick(picked?.let { Fmt.toKg(it, unit) }) }, none = "Automático",
                    )
                }
            },
            onClick = { open = true },
        )
    }
}

@Composable
private fun Muscles(exercise: Exercise) {
    val load = remember(exercise.muscle, exercise.secondary) {
        exercise.secondary.associateWith { 0.45f } + (exercise.muscle to 1f)
    }
    Panel {
        MuscleMap(load, Modifier.widthIn(max = 320.dp).align(Alignment.CenterHorizontally))
        Text(exercise.muscle.label, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        if (exercise.secondary.isNotEmpty()) Text(
            "También ${exercise.secondary.joinToString(", ") { it.label.lowercase() }}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Facts(exercise: Exercise) {
    val facts = listOfNotNull(
        "Equipo" to exercise.equipment.label,
        "Categoría" to exercise.category.label,
        exercise.mechanic?.let { "Mecánica" to it.label },
        exercise.force?.let { "Fuerza" to it.label },
        exercise.level?.let { "Nivel" to it.label },
    )
    Panel {
        facts.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
