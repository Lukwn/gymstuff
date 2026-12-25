package dev.appgym.domain

/** Rango de repeticiones de un objetivo. */
data class RepRange(val min: Int, val max: Int)

/** Fórmulas puras de entrenamiento. Pesos en kg. */
object Calc {
    /** 1RM estimado (Epley). Con una repetición es el propio peso; por encima de 15 no es fiable. */
    fun oneRepMax(weightKg: Double, reps: Double): Double? = when {
        weightKg <= 0 || reps < 1 || reps > 15 -> null
        reps == 1.0 -> weightKg
        else -> weightKg * (1 + reps / 30.0)
    }

    fun volume(weightKg: Double?, reps: Double?): Double = (weightKg ?: 0.0) * (reps ?: 0.0)

    /** Nº de series de un objetivo como "4x8-10" o "3 × 12". */
    fun targetSets(target: String): Int? =
        Regex("""^\s*(\d{1,2})\s*[xX×*]""").find(target)?.groupValues?.get(1)?.toInt()?.takeIf { it in 1..20 }

    private val repsTarget = Regex("""^\s*\d{1,2}\s*[xX×*]\s*(\d{1,3})(?:\s*(?:-|–|a)\s*(\d{1,3}))?""")

    /** Lo que, detrás de las cifras, las convierte en tiempo, distancia, lista de series o decimales. */
    private val notReps = Regex(
        """^(?:\d|\s*[/+\-–'"’″]|\s*[.,]\s*\d|\s*(?:s|sec|seg|segs|segundos?|min|mins|minutos?|m|metros?|km|h)(?!\p{L}))""",
        RegexOption.IGNORE_CASE,
    )

    /** Repeticiones de un objetivo como "3x8-10"; null si no habla de repeticiones o no se entiende. */
    fun targetReps(target: String): RepRange? {
        val match = repsTarget.find(target) ?: return null
        if (notReps.containsMatchIn(target.substring(match.range.last + 1))) return null
        val min = match.groupValues[1].toInt()
        val max = match.groupValues[2].toIntOrNull() ?: min
        return if (min in 1..max) RepRange(min, max) else null
    }
}

/** Mejores marcas de un ejercicio. Las series de calentamiento no cuentan. */
data class Records(
    val maxWeight: Double? = null,
    val oneRepMax: Double? = null,
    val maxReps: Double? = null,
    val maxSetVolume: Double? = null,
    val maxTimeSec: Int? = null,
    val maxDistanceM: Double? = null,
) {
    companion object {
        fun of(sets: List<SetValues>): Records {
            val work = sets.filter { it.effort != Effort.WARMUP.value }
            return Records(
                maxWeight = work.mapNotNull { it.weightKg }.filter { it > 0 }.maxOrNull(),
                oneRepMax = work.mapNotNull { s -> s.weightKg?.let { w -> s.reps?.let { Calc.oneRepMax(w, it) } } }.maxOrNull(),
                maxReps = work.mapNotNull { it.reps }.filter { it > 0 }.maxOrNull(),
                maxSetVolume = work.map { Calc.volume(it.weightKg, it.reps) }.filter { it > 0 }.maxOrNull(),
                maxTimeSec = work.mapNotNull { it.timeSec }.filter { it > 0 }.maxOrNull(),
                maxDistanceM = work.mapNotNull { it.distanceM }.filter { it > 0 }.maxOrNull(),
            )
        }
    }
}

/** Lo que comparten las series guardadas y las filas de estadísticas. */
interface SetValues {
    val workoutExerciseId: Long get() = 0
    val setGroup: Int? get() = null
    val weightKg: Double?
    val reps: Double?
    val timeSec: Int?
    val distanceM: Double?
    val effort: Int?
}

/** Carga relativa por músculo (0..1) contando series: 1 al principal y 0,5 a los secundarios. */
fun muscleLoad(sets: List<Pair<Muscle, List<Muscle>>>): Map<Muscle, Float> {
    val raw = muscleSets(sets)
    val max = raw.values.maxOrNull() ?: return emptyMap()
    return raw.mapValues { (it.value / max).toFloat() }
}

/** Series efectivas por músculo, con el mismo reparto que [muscleLoad]. */
fun muscleSets(sets: List<Pair<Muscle, List<Muscle>>>): Map<Muscle, Double> = buildMap {
    sets.forEach { (main, others) ->
        merge(main, 1.0, Double::plus)
        others.forEach { merge(it, 0.5, Double::plus) }
    }
}
