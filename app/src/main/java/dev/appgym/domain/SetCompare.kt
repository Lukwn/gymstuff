package dev.appgym.domain

import kotlin.math.abs
import kotlin.math.roundToLong

/** Las series de hoy frente a las de la última vez. */
data class MatchedSets<T>(
    /** La equivalente de cada serie de hoy, en su mismo orden; null si no la hay. */
    val previous: List<T?>,
    /** Las de la última vez que quedan por hacer; la primera es la que toca. */
    val pending: List<T>,
)

/**
 * Empareja por orden, los calentamientos entre sí y las de trabajo entre sí. Los grupos casan entero con entero, aunque
 * tengan distinto tamaño. Una serie suelta sí puede casar con un miembro de un grupo: hoy se agrupan después de guardarlas.
 */
fun <T : SetValues> matchSets(today: List<T>, last: List<T>): MatchedSets<T> {
    val match = arrayOfNulls<Int>(today.size)
    val left = mutableListOf<Int>()
    for (work in listOf(true, false)) {
        val old = last.indices.filter { last[it].isWork == work }
        fun midGroup(i: Int) = i in 1..old.lastIndex && last[old[i]].joins(last[old[i - 1]])
        var next = 0
        fun closeGroup() { while (midGroup(next)) next++ }
        var before: T? = null
        today.forEachIndexed { i, set ->
            if (set.isWork != work) return@forEachIndexed
            val prior = before
            val joined = prior != null && set.joins(prior)
            if (!joined && (prior?.setGroup != null || set.setGroup != null)) closeGroup()
            val candidate = old.getOrNull(next)
            val otherGroup = joined && candidate != null && last[candidate].setGroup != null && !midGroup(next)
            if (candidate != null && !otherGroup) {
                match[i] = candidate
                next++
            }
            before = set
        }
        left += old.drop(next)
    }
    // Un calentamiento que quedó atrás ya no se va a hacer.
    val reached = match.filterNotNull().maxOrNull() ?: -1
    return MatchedSets(match.map { it?.let(last::get) }, left.sorted().filter { last[it].isWork || it > reached }.map(last::get))
}

/** Si [next], una de las pendientes, iba en el mismo grupo que la equivalente de la última serie de hoy. */
fun <T : SetValues> MatchedSets<T>.continuesGroup(next: T?): Boolean =
    previous.lastOrNull()?.let { next?.joins(it) } == true

/** Si [next] es el otro lado de la última serie de [today]: las dos van en el mismo grupo. */
fun <T : SetValues> MatchedSets<T>.otherSideNext(today: List<T>, unilateral: Boolean, next: T? = pending.firstOrNull()): Boolean =
    continuesGroup(next) && next?.isWork == today.last().isWork || unilateral && openSide(today)

/** Si a la última le falta el otro lado. Las sueltas van por parejas: marcar el ejercicio no junta las ya hechas. */
private fun openSide(sets: List<SetValues>): Boolean {
    val last = sets.lastOrNull() ?: return false
    if (last.setGroup != null) return sets.count { it.setGroup == last.setGroup } < 2
    return sets.takeLastWhile { it.setGroup == null && it.isWork == last.isWork }.size % 2 == 1
}

private fun SetValues.joins(other: SetValues) = setGroup != null && setGroup == other.setGroup

/** Una serie o un grupo tal como se enseña: lo hecho hoy y lo que queda de él. [number] es null si es de calentamiento. */
data class SeriesBlock<T>(val number: Int?, val done: List<T>, val pending: List<T>)

/** Las series de hoy y las pendientes en bloques, como quedarán al guardarlas. Los números siguen la cuenta de hoy. */
fun <T : SetValues> MatchedSets<T>.blocks(today: List<T>, unilateral: Boolean): List<SeriesBlock<T>> {
    val done = today.runs(pairLoose = false)
    val first = pending.firstOrNull()
    // Lo pendiente que va con la última de hoy: el resto de su grupo o, si era suelta, solo el otro lado.
    val rest = when {
        first == null || first.isWork != today.lastOrNull()?.isWork || !otherSideNext(today, unilateral) -> emptyList()
        continuesGroup(first) -> pending.takeWhile { it.joins(first) }
        else -> listOf(first)
    }
    val all = done.mapIndexed { i, run -> run to if (i == done.lastIndex) rest else emptyList() } +
        pending.drop(rest.size).runs(pairLoose = unilateral).map { emptyList<T>() to it }
    var number = 0
    return all.map { (made, left) -> SeriesBlock(if ((made + left).any { it.isWork }) ++number else null, made, left) }
}

/** Trozos seguidos: cada grupo o serie suelta; con [pairLoose], las sueltas van de dos en dos. */
private fun <T : SetValues> List<T>.runs(pairLoose: Boolean): List<List<T>> {
    val runs = mutableListOf<MutableList<T>>()
    for (set in this) {
        val run = runs.lastOrNull()
        val pairs = pairLoose && run?.size == 1 && set.setGroup == null && run[0].setGroup == null && set.isWork == run[0].isWork
        if (run != null && (pairs || set.joins(run.last()))) run += set else runs += mutableListOf(set)
    }
    return runs
}

/** Diferencia de una magnitud. [better] es null si más o menos no es mejor ni peor. */
data class SetDiff(val metric: Metric, val amount: Double, val better: Boolean?)

fun diffs(now: SetValues, last: SetValues): List<SetDiff> {
    // Con distancia, más o menos tiempo depende de lo que se buscara.
    val covered = (now.distanceM ?: 0.0) > 0 && (last.distanceM ?: 0.0) > 0
    fun diff(metric: Metric, a: Double?, b: Double?): SetDiff? {
        if (a == null || b == null) return null
        val amount = a - b
        if (abs(amount) < 0.01) return SetDiff(metric, 0.0, null)
        return SetDiff(metric, amount, if (metric == Metric.TIME && covered) null else amount > 0)
    }
    return listOfNotNull(
        diff(Metric.WEIGHT, now.weightKg, last.weightKg),
        diff(Metric.REPS, now.reps, last.reps),
        diff(Metric.TIME, now.timeSec?.toDouble(), last.timeSec?.toDouble()),
        diff(Metric.DISTANCE, now.distanceM, last.distanceM),
    )
}

/** Lo que suma un ejercicio en un entreno, sin calentamientos. */
data class SetTotals(val volumeKg: Double, val series: Int, val reps: Double, val timeSec: Int, val distanceM: Double)

fun setTotals(sets: List<SetValues>): SetTotals {
    val work = sets.filter { it.isWork }
    return SetTotals(
        volumeKg = work.sumOf { Calc.volume(it.weightKg, it.reps) },
        series = sets.seriesCount(),
        reps = work.sumOf { it.reps ?: 0.0 },
        timeSec = work.sumOf { it.timeSec ?: 0 },
        distanceM = work.sumOf { it.distanceM ?: 0.0 },
    )
}

private const val MIN_GAP_MS = 10_000L

/**
 * Media de segundos entre el final de cada serie y el comienzo de la siguiente. [series]: primera y última marca (epoch ms) de cada una.
 * Los huecos de menos de 10 s no cuentan: son series apuntadas después, no descansadas.
 */
fun meanGapSec(series: List<LongRange>): Long? {
    val gaps = series.zipWithNext { a, b -> b.first - a.last }.filter { it >= MIN_GAP_MS }
    return if (gaps.isEmpty()) null else (gaps.average() / 1000).roundToLong()
}
