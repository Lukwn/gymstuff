package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.App
import dev.appgym.data.db.PastSession
import dev.appgym.data.db.SetRow
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.repo.Reference
import dev.appgym.data.repo.automaticReference
import dev.appgym.data.repo.bestSet
import dev.appgym.data.repo.sameDayAs
import dev.appgym.domain.Fmt
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.isWork
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.Gutter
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
        modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "Elegir sesión", onClick = onClick)
            .padding(horizontal = Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = colors.onSurfaceVariant)) { append("Comparando con: ") }
                withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)) {
                    append("${Fmt.day(reference.session.startedAt)} · ${reference.session.name}")
                }
            },
            Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Icon(Icons.Outlined.ArrowDropDown, null)
    }
}

private val PastSession.dayName: String get() = name.trim().lowercase()

private class Sessions(val list: List<PastSession>, val sets: Map<Long, List<SetRow>>)

/** [onPick] recibe la sesión elegida; null = la automática. */
@Composable
internal fun ReferenceSheet(
    app: App, workout: Workout, entry: WorkoutExercise, reference: Reference, unit: WeightUnit,
    onDismiss: () -> Unit, onPick: (Long?) -> Unit,
) {
    val data by remember(entry.exerciseId, workout.id, workout.startedAt) {
        val dao = app.db.workouts()
        combine(dao.sessionsBefore(entry.exerciseId, workout.id, workout.startedAt), dao.setRowsOf(entry.exerciseId)) { list, rows ->
            Sessions(list, rows.groupBy { it.workoutExerciseId })
        }.flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(null)
    /** El entreno por el que se filtra, en minúsculas; null = todos. */
    var day by remember { mutableStateOf<String?>(null) }
    FieldSheet("Comparar con", onDismiss) { close ->
        val sessions = data ?: return@FieldSheet
        val days = remember(sessions) { sessions.list.distinctBy { it.dayName }.map { it.dayName to it.name.trim() } }
        val shown = sessions.list.filter { day == null || it.dayName == day }
        val automatic = automaticReference(sessions.list, workout)
        val best = if (shown.size > 1) bestSet(shown.map { sessions.sets[it.entryId].orEmpty() }) else null
        val pick = { id: Long? ->
            onPick(id)
            close()
        }
        if (days.size > 1) ChipRow(
            listOf(null to "Todos") + days, { it.first == day }, { it.second }, { day = it.first }, Modifier.padding(bottom = 8.dp),
        )
        LazyColumn(
            Modifier.weight(1f, fill = false),
            contentPadding = WindowInsets.navigationBars.asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (automatic != null) item(key = "automatica") {
                val where = if (automatic.sameDayAs(workout)) " en ${workout.name}" else ""
                SessionRow("Automática", "La última vez$where: ${Fmt.day(automatic.startedAt)}", !reference.chosen) { pick(null) }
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
        }
    }
}

@Composable
private fun SessionRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().background(if (selected) gym.obi else colors.surfaceContainerLow)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = Gutter, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (selected) gym.onObi else colors.onSurface)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = if (selected) gym.onObi else colors.onSurfaceVariant)
    }
}
