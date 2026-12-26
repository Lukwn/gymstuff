package dev.appgym.timer

import dev.appgym.data.db.Exercise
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

/** La imagen de la notificación: la del ejercicio en curso, con los discos de [weightKg]. */
data class NoticeArt(val exercise: Exercise, val entryId: Long, val weightKg: Double?)

/**
 * Lo que enseña la notificación del entreno. [clockAt] es el inicio del entreno, o el fin del descanso si lo hay, y
 * [restMs] lo que dura ese descanso. [chip] es el texto corto de la isla; el de la cuenta atrás lo da [restChip].
 */
data class Notice(
    val title: String,
    val text: String,
    val workout: String,
    val clockAt: Long,
    val phase: Phase,
    val chip: String? = null,
    val restMs: Long = 0,
    val art: NoticeArt? = null,
)

/** Lo que queda de descanso, redondeado hacia arriba al segundo: "1:23". */
fun restChip(endsAt: Long, now: Long): String {
    val seconds = ((endsAt - now).coerceAtLeast(0) + 999) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

/** [at] es de [placeOf]. [last] son las series de la sesión de referencia del ejercicio, en orden. */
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
    val restTitle = if (phase == Phase.RESTED) "Te has pasado del descanso" else "Descansando"
    val clockAt = rest?.endsAt ?: workout.startedAt
    val restMs = rest?.totalMs ?: 0
    val passed = "Pasado".takeIf { phase == Phase.RESTED }
    if (place == null) {
        val text = when {
            resting -> workout.name
            hasExercises -> "Todos los ejercicios hechos"
            else -> "Añade el primer ejercicio"
        }
        return Notice(if (resting) restTitle else workout.name, text, "", clockAt, phase, passed, restMs)
    }

    val name = place.current.exercise.name
    val stage = when {
        place.complete -> "Series completas"
        place.planned != null -> "Serie ${place.set} de ${place.planned}"
        else -> "Serie ${place.set}"
    }
    val following = place.next?.takeIf { place.complete }?.exercise?.name
    val sameSet = last.filter { it.isWork }.bySeries().getOrNull(place.set - 1)?.takeUnless { place.complete }
    val goal = sameSet?.let { Fmt.group(it, unit) }
    val weight = if (sameSet != null) sameSet.mapNotNull { it.weightKg }.maxOrNull()
    else place.current.sets.lastOrNull()?.weightKg
    val art = NoticeArt(place.current.exercise, place.current.entry.id, weight)
    if (!resting) {
        val text = listOfNotNull(stage, goal, following?.let { "sigue $it" }).joinToString(" · ")
        val chip = "Serie ${place.set}".takeUnless { place.complete }
        return Notice(name, text, workout.name, clockAt, phase, chip, art = art)
    }
    // El nombre, al final: la barra solo deja una línea y es lo que se puede cortar.
    val extra = goal?.let { "Toca $it" } ?: following?.let { "Sigue $it" }
    return Notice(
        restTitle, listOfNotNull(extra, stage, name).joinToString(" · "),
        workout.name, clockAt, phase, passed, restMs, art,
    )
}
