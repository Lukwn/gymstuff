package dev.appgym.ui.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.app
import dev.appgym.data.db.SetRow
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.data.db.WorkoutSet
import dev.appgym.data.repo.AppSettings
import dev.appgym.data.repo.Reference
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
import kotlin.math.abs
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
internal fun rememberAdvice(row: WorkoutExerciseFull, settings: AppSettings, reference: Reference?): ProgressionAdvice? {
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
    return history?.let { h -> remember(h, row, settings, reference) { advise(h, row, settings, reference) } }
}

/** La sesión [entryId] y las anteriores a ella. */
internal fun sessionsFrom(sessions: List<List<SetRow>>, entryId: Long?): List<List<SetRow>> =
    sessions.dropWhile { it.first().workoutExerciseId != entryId }

private fun advise(history: History, row: WorkoutExerciseFull, settings: AppSettings, reference: Reference?): ProgressionAdvice {
    val step = weightStepKg(row.exercise.weightStepKg, history.sessions, settings)
    val tracks = row.entry.tracks
    val target = row.entry.target
    val range = if (target.isNotBlank()) Calc.targetReps(target)
    else history.targets.mapNotNull(Calc::targetReps).maxWithOrNull(compareBy<RepRange> { it.max }.thenByDescending { it.min })
    val from = sessionsFrom(history.sessions, reference?.row?.entry?.id)
    val last = from.firstOrNull()
    if (!history.active || !tracks.reps || tracks.time || tracks.distance || range == null || last == null) {
        return ProgressionAdvice(step, null)
    }
    val sessions = if (tracks.weight) from else from.map { s -> s.map { it.copy(weightKg = null) } }
    // Elegir a mano una sesión antigua no es haber parado: el parón se cuenta desde la última.
    val since = if (reference?.chosen == true) history.sessions.first() else last
    val breakDays = longestBreak(history.trained, Fmt.localDate(since.first().startedAt), LocalDate.now())
    return ProgressionAdvice(step, suggest(row.sets.count { it.isWork }, sessions, range, step, breakDays))
}

internal fun reason(s: Suggestion, unit: WeightUnit): String {
    val step = Fmt.weight(s.stepKg, unit)
    return when (s.advice) {
        Advice.UP -> "Llegaste al tope: sube $step."
        Advice.WAIT_TO_UP -> "Subir $step es mucho salto: llega antes a ${s.goal}."
        Advice.MORE_REPS -> "Hiciste ${s.lastReps}: busca una más."
        Advice.BELOW_RANGE -> "Hiciste ${s.lastReps} y el mínimo es ${s.goal}: busca una más."
        Advice.AT_TOP -> "Ya llegas al tope de ${s.goal}: busca una más."
        Advice.DOWN -> "3 sesiones sin llegar a ${s.goal}: baja $step."
        Advice.HOLD -> "Tras ${s.breakDays} días de parón, repite antes de subir."
        Advice.COMEBACK -> "Tras ${s.breakDays / 7} semanas de parón, vuelve más suave."
    }
}

/** La sugerencia en corto, junto a la serie [set] de la sesión de referencia. */
internal fun suggestionText(s: Suggestion, set: WorkoutSet, unit: WeightUnit): String {
    val kg = s.weightKg
    val old = set.weightKg
    return when {
        kg != null && (old == null || abs(kg - old) > 0.01) -> "prueba ${Fmt.weight(kg, unit)} × ${s.reps}"
        s.reps == s.lastReps -> "repite ${s.reps}"
        else -> "prueba ${s.reps}"
    }
}
