package dev.appgym.timer

import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Calc
import dev.appgym.domain.Fmt
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.bySeries
import dev.appgym.domain.continuesGroup
import dev.appgym.domain.isWork
import dev.appgym.domain.matchSets
import dev.appgym.domain.seriesCount

/** Ejercicio y serie en curso, y el que viene después. */
data class Place(val current: WorkoutExerciseFull, val set: Int, val planned: Int?, val next: WorkoutExerciseFull?) {
    val complete: Boolean get() = planned != null && set > planned
}

/** [exercises] en orden. [viewedId] es el último ejercicio que se abrió. null si no queda ninguno. */
fun placeOf(exercises: List<WorkoutExerciseFull>, viewedId: Long): Place? {
    fun pending(e: WorkoutExerciseFull): Boolean {
        val planned = Calc.targetSets(e.entry.target)
        return e.entry.finishedAt == null && (planned == null || e.sets.seriesCount() < planned)
    }

    val viewed = exercises.indexOfFirst { it.entry.id == viewedId }
    // Los de después de la posición i y, a continuación, los de antes.
    fun around(i: Int) = exercises.drop(i + 1) + exercises.take(i.coerceAtLeast(0))

    val current = exercises.getOrNull(viewed)?.takeIf { it.entry.finishedAt == null }
        ?: around(viewed).firstOrNull(::pending)
        ?: return null
    return Place(
        current = current,
        set = current.sets.seriesCount() + 1,
        planned = Calc.targetSets(current.entry.target),
        next = around(exercises.indexOf(current)).firstOrNull(::pending),
    )
}

/** El segundo brazo se agrupará al guardarlo: hasta entonces se sigue en la misma serie. */
private fun Place.withGroup(last: List<WorkoutSet>): Place {
    val matched = matchSets(current.sets, last)
    val pending = matched.pending.firstOrNull()
    val same = matched.continuesGroup(pending) && pending?.isWork == true && current.sets.last().isWork
    return if (same) copy(set = set - 1) else this
}

/** [RESTED]: el descanso ya acabó pero sigue a la vista. */
enum class Phase { TRAINING, RESTING, RESTED }

/** Lo que enseña la notificación del entreno. [clockAt] es el inicio del entreno, o el fin del descanso si lo hay. */
data class Notice(
    val title: String,
    val text: String,
    val details: String,
    val workout: String,
    val clockAt: Long,
    val phase: Phase,
)

/** [at] es de [placeOf]. [last] son las series de la última vez que se hizo el ejercicio, en orden. */
fun noticeOf(
    workout: Workout,
    hasExercises: Boolean,
    at: Place?,
    last: List<WorkoutSet>,
    rest: Rest?,
    now: Long,
    unit: WeightUnit,
): Notice {
    val place = at?.withGroup(last)
    val phase = when {
        rest == null -> Phase.TRAINING
        // La alarma puede saltar unos milisegundos antes de la hora de fin: eso ya no es descanso.
        rest.endsAt > now + 500 -> Phase.RESTING
        else -> Phase.RESTED
    }
    val resting = phase != Phase.TRAINING
    val restTitle = if (phase == Phase.RESTED) "Descanso terminado" else "Descanso"
    val clockAt = rest?.endsAt ?: workout.startedAt
    if (place == null) {
        val text = when {
            resting -> workout.name
            hasExercises -> "Todos los ejercicios hechos"
            else -> "Añade el primer ejercicio"
        }
        return Notice(if (resting) restTitle else workout.name, text, text, "", clockAt, phase)
    }

    val name = place.current.exercise.name
    val stage = when {
        place.complete -> "Series completas"
        place.planned != null -> "Serie ${place.set} de ${place.planned}"
        else -> "Serie ${place.set}"
    }
    val following = place.next?.takeIf { place.complete }?.let { " · sigue ${it.exercise.name}" }.orEmpty()
    val before = last.filter { it.isWork }
    val sameSet = before.bySeries().getOrNull(place.set - 1)?.takeUnless { place.complete }
    val text =
        if (resting) "$name · ${stage.replaceFirstChar { it.lowercase() }}"
        else stage + following + sameSet?.let { " · última vez ${Fmt.group(it, unit)}" }.orEmpty()
    val target = place.current.entry.target
    // Con comas: las notificaciones juntan los espacios con los que las separa Fmt.sets.
    fun list(sets: List<WorkoutSet>) = sets.bySeries().joinToString { Fmt.group(it, unit) }
    val details = buildList {
        add(if (resting) text else stage + following + if (target.isBlank()) "" else " · objetivo $target")
        if (before.isNotEmpty()) add("Última vez: ${list(before)}")
        if (place.current.sets.isNotEmpty()) add("Hoy: ${list(place.current.sets)}")
    }.joinToString("\n")
    return Notice(if (resting) restTitle else name, text, details, workout.name, clockAt, phase)
}
