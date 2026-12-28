package dev.appgym.ui.programs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.PlanExercise
import dev.appgym.data.db.Rests
import dev.appgym.data.db.Tracks
import dev.appgym.data.repo.AppSettings
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.domain.Fmt
import dev.appgym.domain.planKey
import dev.appgym.ui.components.AccentZone
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.RestPickerDialog
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appFieldColors
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.describe
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.workout.TracksDialog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
private class PlanExerciseVm(val app: App, id: Long) : ViewModel() {
    val repo = ProgramRepo(app)

    /** El día entero: hacen falta los vecinos para las superseries. */
    val day = app.db.programs().observePlan(id).filterNotNull()
        .map { it.plan.dayId }
        .distinctUntilChanged()
        .flatMapLatest { app.db.programs().observeDay(it) }
        .state(null)
}

private val targets = listOf("3x8-12", "4x8-10", "3x12-15", "4x6-8", "5x5", "3x10", "3x30 s")

private enum class RestKind(val label: String, val get: (Rests) -> Int?, val set: (Rests, Int?) -> Rests, val global: (AppSettings) -> Int) {
    WORK("Entre series", { it.work }, { r, v -> r.copy(work = v) }, { it.restWorkSec }),
    WARMUP("Tras calentamiento", { it.warmup }, { r, v -> r.copy(warmup = v) }, { it.restWarmupSec }),
    AFTER("Al terminar el ejercicio", { it.afterExercise }, { r, v -> r.copy(afterExercise = v) }, { it.restAfterExerciseSec }),
}

internal fun Tracks.describe(): String = listOfNotNull(
    "peso".takeIf { weight }, "repeticiones".takeIf { reps }, "tiempo".takeIf { time }, "distancia".takeIf { distance },
).joinToString(", ").replaceFirstChar { it.uppercase() }

/** «5x5» se enseña como «5×5». */
internal fun prettyTarget(target: String): String = target.replace(Regex("""(\d)\s*[xX*]\s*(?=\d)"""), "$1×")

/** Filas bajo un título de sección, cerradas por arriba con su filete. */
@Composable
private fun Ruled(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.ruleTop(MaterialTheme.colorScheme.outlineVariant), content = content)
}

@Composable
internal fun PlanExerciseScreen(nav: NavController, id: Long) {
    val vm = appViewModel { PlanExerciseVm(it, id) }
    val full by vm.day.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    val art = illustrations()

    val rows = full?.exercises.orEmpty()
    val index = rows.indexOfFirst { it.plan.id == id }
    if (index < 0) return Screen("Ejercicio", onBack = { nav.popBackStack() }) { Loading() }
    val row = rows[index]
    val plan = row.plan
    val group = plan.superset?.let { n -> rows.filter { it.plan.superset == n } }.orEmpty().takeIf { it.size > 1 }.orEmpty()
    val next = rows.getOrNull(index + 1)?.takeIf { candidate -> group.none { it.plan.id == candidate.plan.id } }

    var target by remember(id) { mutableStateOf(plan.target) }
    var note by remember(id) { mutableStateOf(plan.note) }
    var editingRest by rememberSaveable { mutableStateOf<RestKind?>(null) }
    var editingTracks by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }

    fun save(change: PlanExercise.() -> PlanExercise = { this }) {
        val updated = plan.copy(target = target, note = note).change()
        vm.app.scope.launch { vm.app.db.programs().upsertPlan(updated) }
    }

    fun link(other: Long) {
        val members = group.map { it.plan.id }.ifEmpty { listOf(id) } +
            rows.first { it.plan.id == other }.plan.let { n ->
                if (n.superset == null) listOf(n.id) else rows.filter { it.plan.superset == n.superset }.map { it.plan.id }
            }
        val number = plan.superset ?: ((rows.maxOfOrNull { it.plan.superset ?: 0 } ?: 0) + 1)
        val ordered = rows.map {
            val current = if (it.plan.id == id) it.plan.copy(target = target, note = note) else it.plan
            if (current.id in members) current.copy(superset = number) else current
        }
        vm.app.scope.launch { vm.repo.arrange(ordered) }
    }

    fun unlink() {
        val members = group.map { it.plan.id }
        val ordered = rows.map {
            val current = if (it.plan.id == id) it.plan.copy(target = target, note = note) else it.plan
            if (current.id in members) current.copy(superset = null) else current
        }
        vm.app.scope.launch { vm.repo.arrange(ordered) }
    }

    Screen(
        row.exercise.name,
        onBack = { nav.popBackStack() },
        subtitle = full?.day?.name,
        actions = { IconButton({ nav.navigate(ExerciseRoute(row.exercise.id)) }) { Icon(Icons.Outlined.Info, "Ver ejercicio") } },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                if (target.isBlank()) {
                    BigTitle("Sin objetivo", Modifier.padding(horizontal = Gutter, vertical = 16.dp), maxHeight = 64.dp)
                } else AccentZone(Modifier.padding(top = 8.dp)) {
                    BigNumber(prettyTarget(target), size = 150.dp)
                    Text("Series y repeticiones", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall)
                }
            }
            item { ChipRow(targets, { it == target }, { it }, { target = it; save() }, Modifier.padding(top = 8.dp)) }
            item {
                OutlinedTextField(
                    target, { target = it; save() }, Modifier.fillMaxWidth().padding(horizontal = Gutter),
                    label = { Text("Series y repeticiones") }, placeholder = { Text("4x8-10") }, singleLine = true, colors = appFieldColors(),
                )
            }
            item { SectionTitle("Descansos") }
            item {
                Ruled {
                    RestKind.entries.forEach { kind ->
                        val own = kind.get(plan.rests)
                        val seconds = Fmt.clock((own ?: kind.global(settings)).toLong())
                        ListRow(
                            kind.label,
                            detail = if (own == null) "Global de Ajustes" else "Solo en este ejercicio",
                            trailing = {
                                Text(seconds, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"))
                            },
                            onClick = { editingRest = kind },
                        )
                    }
                }
            }
            item { SectionTitle("Registro") }
            item {
                val key = planKey(id)
                Ruled {
                    ListRow(
                        "Qué se mide",
                        trailing = {
                            Text(
                                plan.tracks.describe(), Modifier.widthIn(max = 190.dp),
                                style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.End,
                            )
                        },
                        onClick = { editingTracks = true },
                    )
                    if (next != null) ListRow(
                        "Unir en superserie con el siguiente",
                        detail = next.exercise.name,
                        onClick = { link(next.plan.id) },
                    )
                    if (group.isNotEmpty()) ListRow(
                        "Deshacer superserie",
                        detail = group.joinToString(" + ") { it.exercise.name },
                        onClick = ::unlink,
                    )
                    ListRow(
                        "Ilustración",
                        detail = art.describe(row.exercise, key),
                        leading = { ExerciseBadge(row.exercise, entry = key, size = 56.dp) },
                        trailing = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
                        onClick = { nav.navigate(IllustrationRoute(row.exercise.id, key)) },
                    )
                }
            }
            item { SectionTitle("Nota") }
            item { NoteField(note, { note = it; save() }, "Agarre, ritmo, ajuste de la máquina", Modifier.padding(horizontal = Gutter)) }
            item {
                GhostButton(
                    "Quitar del día", { removing = true }, Modifier.fillMaxWidth().padding(Gutter),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    editingRest?.let { kind ->
        RestPickerDialog(kind.label, kind.get(plan.rests) ?: kind.global(settings), "Usar el global", { editingRest = null }) {
            save { copy(rests = kind.set(rests, it)) }
        }
    }
    if (editingTracks) TracksDialog(plan.tracks, { editingTracks = false }) { save { copy(tracks = it) } }
    if (removing) ConfirmDialog("Quitar del día", "Se quitará ${row.exercise.name} de este día.", "Quitar", { removing = false }) {
        vm.app.scope.launch { vm.repo.remove(plan) }
        nav.popBackStack()
    }
}
