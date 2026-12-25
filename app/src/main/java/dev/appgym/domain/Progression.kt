package dev.appgym.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.round

/** Sugerencias de peso y repeticiones, y avisos de estancamiento. Pesos en kg. */

private const val SAME_WEIGHT = 0.01
private const val EPSILON = 1e-6

private fun sameWeight(a: Double?, b: Double?) = if (a == null || b == null) a == b else abs(a - b) <= SAME_WEIGHT

/** Lo que vale cada serie efectiva: en un grupo del mismo peso, el que menos hizo; si el peso baja, el primero. */
data class SeriesMark(val weightKg: Double?, val reps: Double?)

private fun <T : SetValues> representative(group: List<T>): T {
    val first = group.first()
    if (!group.all { sameWeight(it.weightKg, first.weightKg) }) return first
    return group.filter { it.reps != null }.minByOrNull { it.reps!! } ?: first
}

private fun <T : SetValues> representatives(sets: List<T>): List<T> = sets.filter { it.isWork }.bySeries().map(::representative)

private fun SetValues.mark() = SeriesMark(weightKg, reps)

fun seriesMarks(sets: List<SetValues>): List<SeriesMark> = representatives(sets).map { it.mark() }

private const val STEP_SESSIONS = 30
private const val STEP_MIN_WEIGHTS = 3
private const val STEP_MIN_KG = 0.45

private fun cents(v: Double) = round(v * 100) / 100

/** Salto de peso que se ve en el historial ([sessions], la más reciente primero); null si no da para saberlo. */
fun inferredStep(sessions: List<List<SetValues>>): Double? {
    val used = sessions.take(STEP_SESSIONS).flatMap { sets ->
        sets.filter { it.isWork }.mapNotNull { s -> s.weightKg?.takeIf { it > 0 }?.let(::cents) }.distinct()
    }
    val weights = used.groupingBy { it }.eachCount().filterValues { it >= 2 }.keys.sorted()
    if (weights.size < STEP_MIN_WEIGHTS) return null
    return weights.zipWithNext { a, b -> cents(b - a) }.filter { it >= STEP_MIN_KG }.minOrNull()
}

/** Mayor número de días entre días entrenados seguidos de [from, to]; los extremos cuentan como entrenados. */
fun longestBreak(trained: List<LocalDate>, from: LocalDate, to: LocalDate): Int =
    (trained.filter { it in from..to } + from + to).sorted()
        .zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }
        .maxOrNull() ?: 0

enum class Advice { UP, WAIT_TO_UP, MORE_REPS, BELOW_RANGE, AT_TOP, DOWN, HOLD, COMEBACK }

data class Suggestion(
    /** Número de la serie que toca, desde 1. */
    val series: Int,
    /** null = solo repeticiones. */
    val weightKg: Double?,
    val reps: Int,
    val advice: Advice,
    /** Repeticiones de esa serie la última vez. */
    val lastReps: Int,
    /** La cifra del motivo: el tope o el mínimo de repeticiones. */
    val goal: Int,
    val stepKg: Double,
    val breakDays: Int,
)

private const val HOLD_DAYS = 14
private const val COMEBACK_DAYS = 28
private const val COMEBACK_DROP = 0.1
private const val BIG_STEP = 0.1
private const val BIG_STEP_EXTRA_REPS = 2
private const val DOWN_SESSIONS = 3

/** Repeticiones que con [newKg] dan el mismo 1RM (Epley) que [reps] con [kg]. */
private fun sameEffortReps(kg: Double, reps: Int, newKg: Double, range: RepRange): Int =
    floor(30 * (kg * (1 + reps / 30.0) / newKg - 1) + EPSILON).toInt().coerceIn(range.min, range.max)

/**
 * La serie que toca según la misma serie de la última vez. [sessions] va de la más reciente a la más antigua y [todayDone]
 * son las series sueltas de trabajo ya guardadas hoy. null si no hay con qué comparar.
 */
fun suggest(
    todayDone: Int, sessions: List<List<SetValues>>, range: RepRange, stepKg: Double, breakDays: Int,
): Suggestion? {
    val work = sessions.firstOrNull()?.filter { it.isWork } ?: return null
    val reference = work.getOrNull(todayDone) ?: return null
    val i = work.bySeries().indexOfFirst { group -> group.any { it === reference } }
    val mark = seriesMarks(work)[i]
    val r = mark.reps?.let { floor(it).toInt() }?.takeIf { it >= 1 } ?: return null

    fun make(kg: Double?, reps: Int, advice: Advice, goal: Int = range.max) =
        Suggestion(i + 1, kg, reps, advice, r, goal, stepKg, breakDays)

    val w = mark.weightKg?.takeIf { it > 0 }
    if (w == null) return when {
        breakDays >= COMEBACK_DAYS -> make(null, r.coerceIn(range.min, range.max), Advice.COMEBACK)
        breakDays >= HOLD_DAYS -> make(null, r, Advice.HOLD)
        r < range.min -> make(null, r + 1, Advice.BELOW_RANGE, range.min)
        r < range.max -> make(null, r + 1, Advice.MORE_REPS)
        else -> make(null, r + 1, Advice.AT_TOP)
    }

    if (breakDays >= COMEBACK_DAYS) {
        val drop = max(1.0, round(COMEBACK_DROP * w / stepKg)) * stepKg
        return make(if (w - drop > 0) w - drop else w, r.coerceIn(range.min, range.max), Advice.COMEBACK)
    }
    if (breakDays >= HOLD_DAYS) return make(w, r, Advice.HOLD)

    val top = if (stepKg > BIG_STEP * w + EPSILON) range.max + BIG_STEP_EXTRA_REPS else range.max
    if (r >= top) return make(w + stepKg, sameEffortReps(w, r, w + stepKg, range), Advice.UP, top)
    if (r >= range.max) return make(w, r + 1, Advice.WAIT_TO_UP, top)
    if (r >= range.min) return make(w, r + 1, Advice.MORE_REPS)

    val stuck = sessions.size >= DOWN_SESSIONS && sessions.take(DOWN_SESSIONS).all { session ->
        val past = seriesMarks(session).getOrNull(i)
        val reps = past?.reps
        reps != null && sameWeight(past.weightKg, w) && floor(reps) < range.min
    }
    return if (stuck && w - stepKg > 0) make(w - stepKg, sameEffortReps(w, r, w - stepKg, range), Advice.DOWN, range.min)
    else make(w, r + 1, Advice.BELOW_RANGE, range.min)
}

/** Ejercicio sin mejorar; [best] es la mejor serie de las comparadas, la primera en lograrla. */
data class Stall<T>(val best: T)

private const val STALL_HALF = 4
private const val STALL_WINDOW = 2 * STALL_HALF
private const val STALL_MIN_RECENT_DAYS = 21
private const val STALL_MAX_WINDOW_DAYS = 120
private const val STALL_PARKED_DAYS = 45

/** Las series que se comparan de una sesión, con su marca y lo que aportan al total. */
private class Scored<T>(val set: T, val mark: Double, val amount: Double)

/**
 * Compara las 4 últimas sesiones con las 4 anteriores ([sessions], la más antigua primero). [trained] son los días con
 * cualquier entreno: solo dejar de entrenar cuenta como parón, no cambiar de ejercicio.
 * null si mejora en marca o en total, o si no hay base para decirlo.
 */
fun <T : SetValues> stall(sessions: List<Pair<LocalDate, List<T>>>, trained: List<LocalDate>, today: LocalDate): Stall<T>? {
    val window = sessions.filter { s -> s.second.any { it.isWork } }.takeLast(STALL_WINDOW)
    if (window.size < STALL_WINDOW) return null
    fun days(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b)
    val dates = window.map { it.first }
    if (days(dates[STALL_HALF], dates.last()) < STALL_MIN_RECENT_DAYS) return null
    if (days(dates.first(), dates.last()) > STALL_MAX_WINDOW_DAYS || days(dates.last(), today) > STALL_PARKED_DAYS) return null
    if (longestBreak(trained, dates.first(), dates.last()) >= COMEBACK_DAYS) return null

    val scored = scores(window.map { it.second }) ?: return null
    val older = scored.take(STALL_HALF)
    val recent = scored.takeLast(STALL_HALF)
    fun bestMark(part: List<List<Scored<T>>>) = part.maxOf { s -> s.maxOf { it.mark } }
    fun bestTotal(part: List<List<Scored<T>>>) = part.maxOf { s -> s.sumOf { it.amount } }
    if (bestMark(recent) > bestMark(older) + EPSILON || bestTotal(recent) > bestTotal(older) + EPSILON) return null
    return Stall(scored.flatten().maxBy { it.mark }.set)
}

/** La magnitud que sirve para todas las sesiones (1RM, repeticiones, distancia o tiempo); null si se mezclan. */
private fun <T : SetValues> scores(sessions: List<List<T>>): List<List<Scored<T>>>? {
    fun attempt(sets: (List<T>) -> List<T>, mark: (T) -> Double?, amount: (T) -> Double?): List<List<Scored<T>>>? =
        sessions.map { session ->
            sets(session).mapNotNull { s -> mark(s)?.takeIf { it > 0 }?.let { Scored(s, it, amount(s) ?: 0.0) } }
        }.takeIf { all -> all.all { it.isNotEmpty() } }

    val marks: (List<T>) -> List<T> = { representatives(it) }
    val work: (List<T>) -> List<T> = { s -> s.filter { it.isWork } }
    fun weight(s: T) = s.weightKg?.takeIf { it > 0 }
    fun epley(s: T) = weight(s)?.let { w -> s.reps?.takeIf { it > 0 }?.let { w * (1 + it / 30) } }

    attempt(marks, ::epley) { Calc.volume(it.weightKg, it.reps) }?.let { return it }
    if (sessions.any { session -> work(session).any { weight(it) != null } }) return null
    return attempt(marks, { it.reps }, { it.reps })
        ?: attempt(work, { it.distanceM }, { it.distanceM })
        ?: attempt(work, { it.timeSec?.toDouble() }, { it.timeSec?.toDouble() })
}

/** Un aviso ignorado calla hasta que haya 4 sesiones empezadas después. */
fun stallMuted(mutedAt: Long?, starts: List<Long>): Boolean = mutedAt != null && starts.count { it > mutedAt } < STALL_HALF
