package dev.appgym.domain

import kotlin.math.log10
import kotlin.math.roundToInt

enum class Sex(val label: String) { MALE("Hombre"), FEMALE("Mujer") }

enum class Activity(val label: String, val factor: Double) {
    SEDENTARY("Sedentaria", 1.2),
    LIGHT("Ligera", 1.375),
    MODERATE("Moderada", 1.55),
    HIGH("Alta", 1.725),
    VERY_HIGH("Muy alta", 1.9),
}

/** MET aproximado de cada actividad. */
enum class CardioActivity(val label: String, val met: Double) {
    WALK("Caminar", 3.5),
    BRISK_WALK("Caminar rápido", 4.3),
    RUN_8("Correr a 8 km/h", 8.3),
    RUN_10("Correr a 10 km/h", 9.8),
    BIKE("Bici suave", 5.8),
    BIKE_HARD("Bici intensa", 8.0),
    SWIM("Natación", 6.0),
    ELLIPTICAL("Elíptica", 5.0),
    STRENGTH("Pesas", 5.0),
    ROPE("Comba", 11.0),
    HIIT("Intervalos", 8.0),
    YOGA("Yoga", 2.5),
}

enum class GoalStatus(val label: String) { ACTIVE("En curso"), REACHED("Conseguido"), EXPIRED("Vencido") }

/**
 * Carga por lado; [total] es lo que de verdad se puede montar, nunca por encima del objetivo.
 * [missing] negativo: el objetivo no llega a lo que se pesa sin discos.
 */
data class PlateLoad(val perSide: List<Double>, val total: Double, val missing: Double) {
    val exact: Boolean get() = missing == 0.0
    val below: Boolean get() = missing < 0
}

data class PercentRow(val percent: Int, val weight: Double, val reps: Int)

data class HeartZone(val name: String, val fromPercent: Int, val toPercent: Int, val from: Int, val to: Int)

enum class PhaseKind(val label: String) { PREPARE("Preparación"), WORK("Trabajo"), REST("Descanso") }

data class Phase(val kind: PhaseKind, val seconds: Int, val round: Int)

data class IntervalConfig(val prepare: Int = 10, val work: Int = 20, val rest: Int = 10, val rounds: Int = 8) {
    /** Preparación, y por cada ronda trabajo y descanso; tras la última no hay descanso. */
    fun phases(): List<Phase> = buildList {
        if (work <= 0 || rounds <= 0) return@buildList
        if (prepare > 0) add(Phase(PhaseKind.PREPARE, prepare, 1))
        for (r in 1..rounds) {
            add(Phase(PhaseKind.WORK, work, r))
            if (rest > 0 && r < rounds) add(Phase(PhaseKind.REST, rest, r))
        }
    }

    val totalSeconds: Int get() = phases().sumOf { it.seconds }
}

/** Fórmulas corporales puras: kg, cm, años. Una entrada ausente o imposible da null. */
object BodyCalc {
    private val WEIGHT = 20.0..400.0
    private val HEIGHT = 80.0..260.0
    private val AGE = 10..110
    private val GIRTH = 15.0..300.0
    private val WRIST = 10.0..30.0

    private val PERCENT_REPS = listOf(
        100 to 1, 95 to 2, 90 to 4, 85 to 6, 80 to 8, 75 to 10, 70 to 12, 65 to 15, 60 to 18, 55 to 22, 50 to 26,
    )

    fun percentTable(oneRepMax: Double?): List<PercentRow>? =
        oneRepMax?.takeIf { it > 0 && it.isFinite() }?.let { max ->
            PERCENT_REPS.map { (p, reps) -> PercentRow(p, max * p / 100, reps) }
        }

    /**
     * Discos por lado, con existencias ilimitadas de cada medida de [plates]. Busca la carga más alta que no pase
     * del objetivo y, entre iguales, la de menos discos. Sirve en cualquier unidad. [sides]: sitios que se cargan.
     */
    fun plates(target: Double?, bar: Double?, plates: List<Double>, sides: Int = 2): PlateLoad? {
        if (target == null || bar == null || bar < 0 || target < bar || target <= 0 || target > 2000) return null
        fun units(v: Double) = (v * 100).roundToInt()
        val sizes = plates.map(::units).filter { it > 0 }.sortedDescending()
        val side = (units(target) - units(bar)) / sides
        val count = IntArray(side + 1) { Int.MAX_VALUE }
        val used = IntArray(side + 1)
        count[0] = 0
        for (sum in 1..side) for (size in sizes) {
            if (size <= sum && count[sum - size] != Int.MAX_VALUE && count[sum - size] + 1 < count[sum]) {
                count[sum] = count[sum - size] + 1
                used[sum] = size
            }
        }
        var best = side
        while (count[best] == Int.MAX_VALUE) best--
        val loaded = generateSequence(best) { (it - used[it]).takeIf { rest -> rest >= 0 && it > 0 } }
            .filter { it > 0 }.map { used[it] / 100.0 }.toList().sortedDescending()
        val total = units(bar) + best * sides
        return PlateLoad(loaded, total / 100.0, (units(target) - total) / 100.0)
    }

    fun bmi(weightKg: Double?, heightCm: Double?): Double? {
        if (weightKg == null || heightCm == null || weightKg !in WEIGHT || heightCm !in HEIGHT) return null
        val m = heightCm / 100
        return weightKg / (m * m)
    }

    fun bmiCategory(bmi: Double): String = when {
        bmi < 18.5 -> "Peso bajo"
        bmi < 25 -> "Peso normal"
        bmi < 30 -> "Sobrepeso"
        else -> "Obesidad"
    }

    /** Metabolismo basal en kcal/día (Mifflin-St Jeor). */
    fun bmr(sex: Sex, weightKg: Double?, heightCm: Double?, age: Int?): Double? {
        if (weightKg == null || heightCm == null || age == null) return null
        if (weightKg !in WEIGHT || heightCm !in HEIGHT || age !in AGE) return null
        return 10 * weightKg + 6.25 * heightCm - 5 * age + if (sex == Sex.MALE) 5 else -161
    }

    /** Porcentaje de grasa (método de la Marina de EE. UU.). La cadera solo se usa en mujeres. */
    fun bodyFat(sex: Sex, heightCm: Double?, neckCm: Double?, waistCm: Double?, hipsCm: Double?): Double? {
        if (heightCm == null || neckCm == null || waistCm == null) return null
        if (heightCm !in HEIGHT || neckCm !in GIRTH || waistCm !in GIRTH) return null
        val density = if (sex == Sex.MALE) {
            if (waistCm <= neckCm) return null
            1.0324 - 0.19077 * log10(waistCm - neckCm) + 0.15456 * log10(heightCm)
        } else {
            if (hipsCm == null || hipsCm !in GIRTH || waistCm + hipsCm <= neckCm) return null
            1.29579 - 0.35004 * log10(waistCm + hipsCm - neckCm) + 0.22100 * log10(heightCm)
        }
        return (495 / density - 450).takeIf { it in 2.0..70.0 }
    }

    /** 208 − 0,7 × edad. */
    fun maxHeartRate(age: Int?): Int? = age?.takeIf { it in AGE }?.let { (208 - 0.7 * it).roundToInt() }

    fun heartZones(age: Int?): List<HeartZone>? {
        val max = maxHeartRate(age) ?: return null
        val names = listOf("Muy suave", "Suave", "Aeróbica", "Umbral", "Máxima")
        return names.mapIndexed { i, name ->
            val from = 50 + i * 10
            HeartZone(name, from, from + 10, (max * from / 100.0).roundToInt(), (max * (from + 10) / 100.0).roundToInt())
        }
    }

    /** kcal = MET × kg × horas. */
    fun calories(met: Double, weightKg: Double?, minutes: Double?): Double? {
        if (weightKg == null || minutes == null || met <= 0 || weightKg !in WEIGHT || minutes <= 0 || minutes > 1440) return null
        return met * weightKg * minutes / 60
    }

    /** Proporciones clásicas (McCallum): el pecho es 6,5 veces la muñeca y el resto sale del pecho. */
    fun proportions(wristCm: Double?): Map<MeasureType, Double>? {
        if (wristCm == null || wristCm !in WRIST) return null
        val chest = wristCm * 6.5
        return linkedMapOf(
            MeasureType.CHEST to chest,
            MeasureType.HIPS to chest * 0.85,
            MeasureType.WAIST to chest * 0.70,
            MeasureType.THIGH_R to chest * 0.53,
            MeasureType.NECK to chest * 0.37,
            MeasureType.BICEPS_R_FLEXED to chest * 0.36,
            MeasureType.CALF_R to chest * 0.34,
            MeasureType.FOREARM_R to chest * 0.29,
        )
    }

    /** Parte del camino recorrida, 0..1. Vale para metas al alza y a la baja. */
    fun goalProgress(start: Double, current: Double, target: Double): Float = when {
        goalReached(start, current, target) -> 1f
        target == start -> 0f
        else -> ((current - start) / (target - start)).coerceIn(0.0, 1.0).toFloat()
    }

    fun goalReached(start: Double, current: Double, target: Double): Boolean =
        if (target >= start) current >= target - 1e-6 else current <= target + 1e-6

    fun goalStatus(start: Double, current: Double, target: Double, expired: Boolean): GoalStatus = when {
        goalReached(start, current, target) -> GoalStatus.REACHED
        expired -> GoalStatus.EXPIRED
        else -> GoalStatus.ACTIVE
    }
}
