package dev.appgym.ui.workout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.app
import dev.appgym.data.db.SetRow
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.data.repo.AppSettings
import dev.appgym.domain.Advice
import dev.appgym.domain.Calc
import dev.appgym.domain.Fmt
import dev.appgym.domain.RepRange
import dev.appgym.domain.SetValues
import dev.appgym.domain.Suggestion
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.inferredStep
import dev.appgym.domain.isWork
import dev.appgym.domain.longestBreak
import dev.appgym.domain.suggest
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/** Las sesiones de un ejercicio a partir de sus series, la más reciente primero. */
internal fun pastSessions(rows: List<SetRow>): List<List<SetRow>> = rows.groupBy { it.workoutExerciseId }.values
    .sortedWith(compareByDescending<List<SetRow>> { it.first().startedAt }.thenByDescending { it.first().workoutExerciseId })

/** Salto de peso de un ejercicio: el propio, el que se ve en el historial o el de Ajustes. */
internal fun weightStepKg(own: Double?, sessions: List<List<SetValues>>, settings: AppSettings): Double =
    own ?: inferredStep(sessions) ?: Fmt.toKg(settings.weightStep, settings.weightUnit)

internal class ProgressionAdvice(val stepKg: Double, val suggestion: Suggestion?)

private class History(val active: Boolean, val sessions: List<List<SetRow>>, val trained: List<LocalDate>, val targets: List<String>)

/** null mientras carga. */
@Composable
internal fun rememberAdvice(row: WorkoutExerciseFull, settings: AppSettings): ProgressionAdvice? {
    val app = LocalContext.current.app
    val exerciseId = row.exercise.id
    val workoutId = row.entry.workoutId
    val history by remember(exerciseId, workoutId) {
        combine(
            app.db.workouts().setRowsOf(exerciseId), app.db.workouts().headers(), app.db.programs().targetsOf(exerciseId),
        ) { rows, headers, targets ->
            headers.firstOrNull { it.id == workoutId }?.let { current ->
                History(
                    active = current.status == WorkoutStatus.ACTIVE,
                    sessions = pastSessions(rows.filter { it.workoutId != current.id && it.startedAt < current.startedAt }),
                    trained = headers.filter { it.status == WorkoutStatus.DONE && it.startedAt < current.startedAt }
                        .map { Fmt.localDate(it.startedAt) },
                    targets = targets,
                )
            }
        }.flowOn(Dispatchers.Default)
    }.collectAsStateWithLifecycle(null)
    return history?.let { h -> remember(h, row, settings) { advise(h, row, settings) } }
}

private fun advise(history: History, row: WorkoutExerciseFull, settings: AppSettings): ProgressionAdvice {
    val step = weightStepKg(row.exercise.weightStepKg, history.sessions, settings)
    val tracks = row.entry.tracks
    val target = row.entry.target
    val range = if (target.isNotBlank()) Calc.targetReps(target)
    else history.targets.mapNotNull(Calc::targetReps).maxWithOrNull(compareBy<RepRange> { it.max }.thenByDescending { it.min })
    val last = history.sessions.firstOrNull()
    if (!history.active || !tracks.reps || tracks.time || tracks.distance || range == null || last == null) {
        return ProgressionAdvice(step, null)
    }
    val sessions = if (tracks.weight) history.sessions else history.sessions.map { s -> s.map { it.copy(weightKg = null) } }
    val breakDays = longestBreak(history.trained, Fmt.localDate(last.first().startedAt), LocalDate.now())
    return ProgressionAdvice(step, suggest(row.sets.count { it.isWork }, sessions, range, step, breakDays))
}

private fun reason(s: Suggestion, unit: WeightUnit): String {
    val step = Fmt.weight(s.stepKg, unit)
    return when (s.advice) {
        Advice.UP -> "Llegaste al tope: sube $step."
        Advice.WAIT_TO_UP -> "Subir $step es mucho salto: llega antes a ${s.goal}."
        Advice.MORE_REPS -> "La última vez hiciste ${s.lastReps}: busca una más."
        Advice.BELOW_RANGE -> "Hiciste ${s.lastReps} y el mínimo es ${s.goal}: busca una más."
        Advice.AT_TOP -> "Ya llegas al tope de ${s.goal}: busca una más."
        Advice.DOWN -> "3 sesiones sin llegar a ${s.goal}: baja $step."
        Advice.HOLD -> "Tras ${s.breakDays} días de parón, repite antes de subir."
        Advice.COMEBACK -> "Tras ${s.breakDays / 7} semanas de parón, vuelve más suave."
    }
}

@Composable
internal fun SuggestionLine(s: Suggestion, unit: WeightUnit, onUse: () -> Unit) {
    val value = s.weightKg?.let { "${Fmt.weight(it, unit)} × ${s.reps}" } ?: "${s.reps} reps"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Sugerencia serie ${s.series}: $value", style = MaterialTheme.typography.titleSmall)
            Text(reason(s, unit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onUse, Modifier.heightIn(min = 48.dp)) { Text("Usar") }
    }
}
