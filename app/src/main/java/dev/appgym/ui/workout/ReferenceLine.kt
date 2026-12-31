package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.App
import dev.appgym.data.db.PastSession
import dev.appgym.data.db.SetRow
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.repo.Reference
import dev.appgym.data.repo.bestSet
import dev.appgym.domain.Fmt
import dev.appgym.domain.SessionText
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.isWork
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.appFieldColors
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.library.FieldSheet
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/** Con qué sesión se está comparando; al tocarla se elige otra. */
@Composable
internal fun ReferenceLine(reference: Reference, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(role = Role.Button, onClickLabel = "Elegir sesión", onClick = onClick)
            .ruleBottom(colors.outlineVariant)
            .padding(horizontal = Gutter, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Frente al ${Fmt.day(reference.session.startedAt)}",
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text("Cambiar", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

private val PastSession.dayName: String get() = name.trim().lowercase()

private class Sessions(val list: List<PastSession>, val sets: Map<Long, List<SetRow>>, val texts: Map<Long, SessionText>)

/** [onPick] recibe la sesión elegida; null = la automática. */
@Composable
internal fun ReferenceSheet(
    app: App, workout: Workout, entry: WorkoutExercise, reference: Reference, unit: WeightUnit,
    onDismiss: () -> Unit, onPick: (Long?) -> Unit,
) {
    val data by remember(entry.exerciseId, workout.id, workout.startedAt) {
        val dao = app.db.workouts()
        combine(dao.sessionsBefore(entry.exerciseId, workout.id, workout.startedAt), dao.setRowsOf(entry.exerciseId)) { list, rows ->
            val texts = list.associate { it.entryId to SessionText(it.name, Fmt.localDate(it.startedAt)) }
            Sessions(list, rows.groupBy { it.workoutExerciseId }, texts)
        }.flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(null)
    /** El entreno por el que se filtra, en minúsculas; null = todos. */
    var day by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    /** Desde que se toca el buscador la hoja se queda a toda altura: así el campo no salta al filtrar. */
    var searching by remember { mutableStateOf(false) }
    FieldSheet("Comparar con", onDismiss) { close ->
        // Aquí dentro: la hoja es otra ventana, con su propio foco.
        val focus = LocalFocusManager.current
        val sessions = data ?: return@FieldSheet
        val days = remember(sessions) { sessions.list.distinctBy { it.dayName }.map { it.dayName to it.name.trim() } }
        val shown = remember(sessions, day, query) {
            sessions.list.filter { (day == null || it.dayName == day) && sessions.texts.getValue(it.entryId).matches(query) }
        }
        val automatic = sessions.list.firstOrNull()
        val best = if (shown.size > 1) bestSet(shown.map { sessions.sets[it.entryId].orEmpty() }) else null
        val pick = { id: Long? ->
            onPick(id)
            close()
        }
        LazyColumn(
            Modifier.weight(1f, fill = searching).imePadding(),
            contentPadding = WindowInsets.navigationBars.exclude(WindowInsets.ime).asPaddingValues(),
        ) {
            if (sessions.list.size > 1) item(key = "buscar") {
                OutlinedTextField(
                    query, { query = it },
                    Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 12.dp, bottom = 8.dp)
                        .onFocusChanged { if (it.isFocused) searching = true },
                    placeholder = { Text("Buscar por entreno o fecha") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Outlined.Close, "Borrar búsqueda") }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    colors = appFieldColors(),
                )
            }
            if (days.size > 1) item(key = "entrenos") {
                ChipRow(
                    listOf(null to "Todos") + days, { it.first == day }, { it.second }, { day = it.first },
                    Modifier.padding(bottom = 8.dp),
                )
            }
            if (automatic != null && query.isBlank()) item(key = "automatica") {
                SessionRow("Automática", "La última vez: ${Fmt.day(automatic.startedAt)} · ${automatic.name}", !reference.chosen) { pick(null) }
            }
            if (best != null) item(key = "mejor") {
                val session = sessions.list.first { it.entryId == best.workoutExerciseId }
                SessionRow("La mejor", "${Fmt.day(session.startedAt)} · ${Fmt.set(best, unit)}", false) { pick(session.entryId) }
            }
            items(shown, key = { it.entryId }) { session ->
                val sets = sessions.sets[session.entryId].orEmpty()
                SessionRow(
                    "${Fmt.day(session.startedAt)} · ${session.name}", Fmt.sets(sets.filter { it.isWork }.ifEmpty { sets }, unit),
                    reference.chosen && reference.session.entryId == session.entryId,
                ) { pick(session.entryId) }
            }
            if (shown.isEmpty() && sessions.list.isNotEmpty()) item {
                EmptyState(Icons.Outlined.Search, "Sin resultados", "Prueba con otro entreno u otra fecha.")
            }
        }
    }
}

@Composable
private fun SessionRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().background(if (selected) gym.ink else colors.background)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .ruleBottom(colors.outlineVariant)
            .heightIn(min = 56.dp).padding(horizontal = Gutter, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (selected) gym.onInk else colors.onSurface)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = if (selected) gym.onInk else colors.onSurfaceVariant)
    }
}
