package dev.appgym.data.repo

import dev.appgym.data.db.PastSession
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.domain.Records
import dev.appgym.domain.SetValues

/** El nombre de un entreno sin rutina. */
const val FREE_WORKOUT = "Entreno libre"

/** Nombres puestos por defecto (aquí y al importar): no dicen qué se entrenó. */
private val genericNames = listOf(FREE_WORKOUT, "Entreno")

/** La sesión con la que se compara un ejercicio de un entreno. [chosen]: la eligió el usuario. */
data class Reference(val session: PastSession, val row: WorkoutExerciseFull, val chosen: Boolean)

/** El mismo día de rutina o, si no, un entreno con el mismo nombre. */
fun PastSession.sameDayAs(workout: Workout): Boolean {
    if (dayId != null && dayId == workout.dayId) return true
    val own = name.trim()
    return own.equals(workout.name.trim(), ignoreCase = true) && genericNames.none { it.equals(own, ignoreCase = true) }
}

/** La última vez en ese mismo día; si no la hay, la última. [sessions] va de la más reciente a la más antigua. */
fun automaticReference(sessions: List<PastSession>, workout: Workout): PastSession? =
    sessions.firstOrNull { it.sameDayAs(workout) } ?: sessions.firstOrNull()

/** Lo que decide cuál es la mejor, por orden: manda la primera que tenga alguna sesión. */
private val magnitudes: List<(Records) -> Double?> = listOf(
    { it.oneRepMax }, { it.maxWeight }, { it.maxReps }, { it.maxDistanceM }, { it.maxTimeSec?.toDouble() },
)

/** La mejor serie de trabajo de [sessions] (la más reciente primero, que gana a igualdad); null si ninguna puntúa. */
fun <T : SetValues> bestSet(sessions: List<List<T>>): T? {
    val scored = sessions.flatten().map { it to Records.of(listOf(it)) }
    val magnitude = magnitudes.firstOrNull { m -> scored.any { m(it.second) != null } } ?: return null
    return scored.filter { magnitude(it.second) != null }.maxByOrNull { magnitude(it.second)!! }?.first
}

/** La sesión de [bestSet]. */
fun <T : SetValues> bestSession(sessions: List<List<T>>): List<T>? =
    bestSet(sessions)?.let { best -> sessions.first { session -> session.any { it === best } } }
