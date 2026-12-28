package dev.appgym.ui.workout

import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Fmt
import dev.appgym.domain.Records
import dev.appgym.domain.WeightUnit

/** Una marca batida: la cifra pasa de [from] a [to]. */
internal class BeatenRecord(val from: Double, val to: Double, val unit: String, val detail: String) : java.io.Serializable

/** Qué marca de [old] supera [set]: primero el peso, luego el 1RM, las repeticiones, la distancia y el tiempo. */
internal fun beatenRecord(name: String, set: WorkoutSet, old: Records, unit: WeightUnit): BeatenRecord? {
    val mine = Records.of(listOf(set))
    fun beaten(now: Double?, before: Double?) = now != null && before != null && now > before + 1e-6
    val reps = set.reps?.let { " × ${Fmt.num(it)}" }.orEmpty()
    val time = if ((mine.maxTimeSec ?: 0) < 300) 1.0 else 60.0
    return when {
        beaten(mine.maxWeight, old.maxWeight) -> BeatenRecord(
            old.maxWeight!! * unit.perKg, mine.maxWeight!! * unit.perKg, unit.label + reps, "$name · antes ${Fmt.weight(old.maxWeight, unit)}",
        )
        beaten(mine.oneRepMax, old.oneRepMax) -> BeatenRecord(
            old.oneRepMax!! * unit.perKg, mine.oneRepMax!! * unit.perKg, "${unit.label} de 1RM",
            "$name · antes ${Fmt.oneRepMax(old.oneRepMax, unit)}",
        )
        set.weightKg == null && beaten(mine.maxReps, old.maxReps) ->
            BeatenRecord(old.maxReps!!, mine.maxReps!!, "reps", "$name · antes ${Fmt.num(old.maxReps)}")
        beaten(mine.maxDistanceM, old.maxDistanceM) ->
            BeatenRecord(old.maxDistanceM!!, mine.maxDistanceM!!, "m", "$name · antes ${Fmt.distance(old.maxDistanceM)}")
        beaten(mine.maxTimeSec?.toDouble(), old.maxTimeSec?.toDouble()) -> BeatenRecord(
            old.maxTimeSec!! / time, mine.maxTimeSec!! / time, if (time == 1.0) "s" else "min", "$name · antes ${Fmt.clock(old.maxTimeSec.toLong())}",
        )
        else -> null
    }
}
