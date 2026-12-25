package dev.appgym.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.SetRow
import dev.appgym.data.db.Workout
import dev.appgym.domain.Category
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import dev.appgym.domain.Session
import dev.appgym.domain.Stall
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.isWork
import dev.appgym.domain.sessionOf
import dev.appgym.domain.stall
import dev.appgym.domain.stallMuted
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.nav.WorkoutResultsRoute
import dev.appgym.ui.nav.WorkoutRoute
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Un entreno con sus cifras ya calculadas. */
internal class WorkoutItem(val workout: Workout, val session: Session)

/** En el mismo orden que [headers]. */
internal fun workoutItems(headers: List<Workout>, rows: List<SetRow>): List<WorkoutItem> {
    val sets = rows.groupBy { it.workoutId }
    return headers.map { w ->
        WorkoutItem(w, sessionOf(w.id, Fmt.localDate(w.startedAt), w.durationSec ?: 0, sets[w.id].orEmpty()))
    }
}

internal val List<WorkoutItem>.doneSessions: List<Session>
    get() = filter { it.workout.status == WorkoutStatus.DONE }.map { it.session }

internal fun NavController.open(workout: Workout) {
    if (workout.status == WorkoutStatus.DONE) navigate(WorkoutResultsRoute(workout.id)) else navigate(WorkoutRoute(workout.id))
}

internal fun seriesText(n: Int) = if (n == 1) "1 serie" else "$n series"

internal fun workoutsText(n: Int) = if (n == 1) "1 entreno" else "$n entrenos"

@Composable
internal fun WorkoutRow(nav: NavController, item: WorkoutItem, unit: WeightUnit) {
    val w = item.workout
    val s = item.session
    ListRow(
        w.name,
        detail = when (w.status) {
            WorkoutStatus.PLANNED -> "Planificado · ${Fmt.time(w.startedAt)}"
            WorkoutStatus.ACTIVE -> "En curso"
            WorkoutStatus.DONE -> "${Fmt.duration(s.durationSec)} · ${seriesText(s.sets)} · ${Fmt.volume(s.volumeKg, unit)}"
        },
        leading = {
            Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.date(w.startedAt, "d"), style = MaterialTheme.typography.headlineSmall)
                Text(
                    Fmt.date(w.startedAt, "MMM"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        },
        onClick = { nav.open(w) },
    )
}

/**
 * El aviso de estancamiento de [exercise] con sus series de entrenos terminados ([rows], por fecha) y los días entrenados.
 * null si no lo hay, está ignorado o el ejercicio no lleva aviso.
 */
internal fun stallOf(exercise: Exercise, rows: List<SetRow>, trained: List<LocalDate>, today: LocalDate): Stall<SetRow>? {
    if (exercise.isArchived || exercise.category == Category.CARDIO || exercise.category == Category.STRETCHING) return null
    val sessions = rows.groupBy { it.workoutId }.values.filter { sets -> sets.any { it.isWork } }
    if (stallMuted(exercise.stallMutedAt, sessions.map { it.first().startedAt })) return null
    return stall(sessions.map { Fmt.localDate(it.first().startedAt) to it }, trained, today)
}

internal fun muteStall(app: App, exerciseId: Long) {
    app.scope.launch { app.db.exercises().muteStall(exerciseId, System.currentTimeMillis()) }
}

/** Barras horizontales de series por músculo, de más a menos. */
@Composable
internal fun MuscleBars(sets: Map<Muscle, Double>, modifier: Modifier = Modifier) {
    val max = sets.values.maxOrNull() ?: return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sets.entries.sortedByDescending { it.value }.forEach { (muscle, value) ->
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(muscle.label, Modifier.width(104.dp), style = MaterialTheme.typography.bodySmall)
                Box(
                    Modifier.weight(1f).height(10.dp).clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        Modifier.fillMaxWidth((value / max).toFloat()).fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Text(Fmt.num(value, 1), Modifier.width(40.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            }
        }
    }
}
