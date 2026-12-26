package dev.appgym.data.repo

import dev.appgym.data.db.PastSession
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.domain.Records
import dev.appgym.domain.SetValues

/** La sesión con la que se compara un ejercicio de un entreno. [chosen]: la eligió el usuario. */
data class Reference(val session: PastSession, val row: WorkoutExerciseFull, val chosen: Boolean)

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
