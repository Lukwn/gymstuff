package dev.appgym.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** El resumen de una semana. Pesos en kg. Nada posterior al fin de la semana cuenta: los antiguos no cambian. */

data class WeekSession(val workoutId: Long, val date: LocalDate, val durationSec: Long)

data class WeekSet(
    val workoutId: Long,
    val exerciseId: Long,
    val date: LocalDate,
    val muscle: Muscle,
    val secondary: List<Muscle> = emptyList(),
    override val workoutExerciseId: Long = 0,
    override val setGroup: Int? = null,
    override val weightKg: Double? = null,
    override val reps: Double? = null,
    override val timeSec: Int? = null,
    override val distanceM: Double? = null,
    override val effort: Int? = null,
) : SetValues

data class WeekExercise(val id: Long, val name: String, val category: Category, val mechanic: Mechanic?)

data class Weighing(val date: LocalDate, val kg: Double)

data class WeekInput(
    /** Primer día de la semana que se resume. */
    val start: LocalDate,
    val sessions: List<WeekSession>,
    val sets: List<WeekSet>,
    val exercises: List<WeekExercise>,
    val weights: List<Weighing> = emptyList(),
    val goal: UserGoal? = null,
    val weeklyDays: Int? = null,
    val level: Level? = null,
    /** Pasos de cada día, de la semana y de antes; los días sin datos no vienen. */
    val steps: Map<LocalDate, Long> = emptyMap(),
)

/** [days] son los 7 de la semana; las medias son de los días con datos, y [usual] de las [weeks] semanas de antes. */
data class WeekSteps(val days: List<DaySteps>, val average: Long, val usual: Long?, val weeks: Int)

enum class WeekKind { FIRST, SECOND, BACK, STRONG, USUAL, SOFT }

/** Lo que se dibuja semana a semana. */
enum class WeekMetric(val unit: String) {
    HEAVY("series pesadas"), SERIES("series"), DAYS("días"), MINUTES("minutos");

    fun of(f: WeekFigures): Double = when (this) {
        HEAVY -> f.heavy
        SERIES -> f.series
        DAYS -> f.days
        MINUTES -> (f.timeSec / 60).roundToInt().toDouble()
    }
}

/** Cifras de una semana, o la media de varias. */
data class WeekFigures(
    val days: Double = 0.0,
    val series: Double = 0.0,
    val heavy: Double = 0.0,
    val volumeKg: Double = 0.0,
    val timeSec: Double = 0.0,
    val cardioSec: Double = 0.0,
)

/** Un básico: su mejor 1RM de la semana, la media de las de antes y la serie que lo dio. */
data class Lift(
    val exerciseId: Long,
    val name: String,
    val oneRepMaxKg: Double,
    val averageKg: Double,
    val best: WeekSet,
) {
    val ratio: Double get() = oneRepMaxKg / averageKg
}

data class Mark(val exerciseId: Long, val name: String, val metric: Metric, val set: WeekSet, val previous: WeekSet)

/** [average] es null si la semana no se compara. */
data class MuscleCount(val muscle: Muscle, val sets: Double, val average: Double?)

enum class WeightChange { SAME, DOWN, DOWN_FAST, UP }

/** Media de las pesadas de una semana; null sin ninguna. */
data class WeightWeek(val start: LocalDate, val kg: Double?)

data class WeightTrend(
    /** Cinco semanas, de la más antigua a esta. */
    val weeks: List<WeightWeek>,
    val points: List<Weighing>,
    val currentKg: Double,
    /** Pesadas de esta semana. */
    val count: Int,
    val change: WeightChange,
)

enum class VarietyKind(val label: String, val muscles: Set<Muscle>) {
    LEGS(
        "Pierna",
        setOf(
            Muscle.QUADRICEPS, Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.CALVES, Muscle.ADDUCTORS, Muscle.ABDUCTORS,
        ),
    ),
    PUSH("Empuje", setOf(Muscle.CHEST, Muscle.SHOULDERS, Muscle.TRICEPS)),
    PULL("Tirón", setOf(Muscle.LATS, Muscle.MIDDLE_BACK, Muscle.TRAPS, Muscle.BICEPS, Muscle.FOREARMS)),
    CORE("Abdomen", setOf(Muscle.ABDOMINALS, Muscle.LOWER_BACK)),
    CARDIO("Cardio", emptySet()),
}

data class Variety(val kind: VarietyKind, val series: Int, val cardioSec: Long) {
    val done: Boolean get() = if (kind == VarietyKind.CARDIO) cardioSec > 0 else series > 0
}

data class TrainedWeek(val start: LocalDate, val days: Set<LocalDate>)

/** El consejo, sin texto: lo forma `adviceText`. */
sealed interface WeekTip {
    data class EaseBack(val breakDays: Int) : WeekTip
    data object FirstSteps : WeekTip
    data class Return(val usualDays: Int) : WeekTip
    /** [best]: la mejor serie de la semana. */
    data class Stalled(val name: String, val oneRepMaxKg: Double, val weightKg: Double, val reps: Int) : WeekTip
    data class MoreHeavy(val heavy: Int, val average: Double) : WeekTip
    data class Lagging(val muscle: Muscle, val sets: Double, val average: Double, val extra: Int) : WeekTip
    data class EaseOff(val series: Int, val average: Double) : WeekTip
    data object KeepStrength : WeekTip
    data class Missing(val kind: VarietyKind) : WeekTip
    data class KeepGoing(val days: Int) : WeekTip
    data class Again(val days: Int, val strengthHeld: Boolean) : WeekTip
}

enum class WeekStory { COVER, WEEK, LEAD, SECOND, STEPS, ADVICE, SHARE }

data class WeekSummary(
    val start: LocalDate,
    val goal: UserGoal?,
    val weeklyDays: Int?,
    val level: Level?,
    val kind: WeekKind,
    /** Días sin entrenar antes de volver; solo con [WeekKind.BACK]. */
    val breakDays: Int?,
    /** La vuelta del parón ha sido esta misma semana. */
    val returnedThisWeek: Boolean,
    val current: WeekFigures,
    /** Las semanas con que se compara, de la más antigua a la anterior; vacía si no se compara. */
    val previous: List<WeekFigures>,
    val average: WeekFigures?,
    val metric: WeekMetric,
    /** El destacado primero. */
    val lifts: List<Lift>,
    /** Media de los cocientes de [lifts] con su media; null sin básicos. */
    val strength: Double?,
    val marks: List<Mark>,
    val muscles: List<MuscleCount>,
    val lagging: List<MuscleCount>,
    /** Solo al bajar de peso, y con datos. */
    val weight: WeightTrend?,
    /** Los cinco tipos, los hechos primero. */
    val variety: List<Variety>,
    /** Tipos hechos la semana anterior; null si no se compara. */
    val lastWeekTypes: Int?,
    /** Cinco semanas, de la más antigua a esta. */
    val grid: List<TrainedWeek>,
    /** Semanas seguidas, contando esta, con los días propuestos. */
    val streak: Int,
    val tip: WeekTip,
    /** Null sin días suficientes; no cuenta para el titular ni el consejo. */
    val steps: WeekSteps?,
    val stories: List<WeekStory>,
) {
    val compared: Boolean get() = average != null
    val days: Int get() = current.days.toInt()
    val types: Int get() = variety.count { it.done }
}

private const val BASE_WEEKS = 4
private const val MIN_BASE = 2
private const val BREAK_DAYS = 14
private const val SHOWN_WEEKS = 5
private const val MAX_LIFTS = 4
private const val HEAVY = 0.8
private const val HEAVY_WEEKS = 12L
private const val STRONG_SCORE = 1.10
private const val USUAL_SCORE = 0.85
private const val EPSILON = 1e-9
private const val MIN_STEP_DAYS = 4

private val Category.liftable get() = this != Category.CARDIO && this != Category.STRETCHING

fun weekSummary(input: WeekInput): WeekSummary? {
    val start = input.start
    val end = start.plusDays(6)
    val sessions = input.sessions.filter { it.date <= end }
    if (sessions.none { it.date >= start }) return null
    val exercises = input.exercises.associateBy { it.id }
    val work = input.sets.filter { it.date <= end && it.isWork }.sortedBy { it.date }

    fun weekOf(date: LocalDate) = date.minusDays(Math.floorMod(ChronoUnit.DAYS.between(start, date), 7L))
    val setsByWeek = work.groupBy { weekOf(it.date) }
    val sessionsByWeek = sessions.groupBy { weekOf(it.date) }
    fun setsOf(week: LocalDate) = setsByWeek[week].orEmpty()
    fun daysOf(week: LocalDate) = sessionsByWeek[week].orEmpty().map { it.date }.toSet()

    val dates = sessions.map { it.date }.distinct().sorted()
    val comeback = dates.zipWithNext().lastOrNull { (a, b) -> ChronoUnit.DAYS.between(a, b) >= BREAK_DAYS }
    val limit = weekOf(comeback?.second ?: dates.first())
    val base = (BASE_WEEKS downTo 1).map { start.minusWeeks(it.toLong()) }.filter { it >= limit }
    val compared = base.size >= MIN_BASE

    // Pesada: respecto al mejor 1RM de las últimas 12 semanas, la misma vara para todas las que se comparan.
    val heavyFrom = start.minusWeeks(HEAVY_WEEKS - 1)
    val reference = work.filter { it.date >= heavyFrom }.groupBy { it.exerciseId }
        .mapValues { Metric.ONE_REP_MAX.ofSession(it.value) }
    fun isHeavy(s: WeekSet) = reference[s.exerciseId]?.let { (s.weightKg ?: 0.0) >= HEAVY * it - EPSILON } == true
    fun isCardio(s: WeekSet) = exercises[s.exerciseId]?.category == Category.CARDIO

    fun figures(week: LocalDate): WeekFigures {
        val sets = setsOf(week)
        return WeekFigures(
            days = daysOf(week).size.toDouble(),
            series = sets.bySeries().size.toDouble(),
            heavy = sets.filter(::isHeavy).bySeries().size.toDouble(),
            volumeKg = sets.sumOf { Calc.volume(it.weightKg, it.reps) },
            timeSec = sessionsByWeek[week].orEmpty().sumOf { it.durationSec }.toDouble(),
            cardioSec = sets.filter(::isCardio).sumOf { it.timeSec ?: 0 }.toDouble(),
        )
    }

    fun variety(week: LocalDate): List<Variety> {
        val (cardio, rest) = setsOf(week).partition(::isCardio)
        return VarietyKind.entries.map { kind ->
            if (kind == VarietyKind.CARDIO) {
                Variety(kind, cardio.bySeries().size, cardio.sumOf { (it.timeSec ?: 0).toLong() })
            } else {
                Variety(kind, rest.filter { it.muscle in kind.muscles }.bySeries().size, 0)
            }
        }
    }

    val current = figures(start)
    val previous = if (compared) base.map(::figures) else emptyList()
    val average = if (previous.isEmpty()) null else {
        fun mean(value: (WeekFigures) -> Double) = previous.sumOf(value) / previous.size
        WeekFigures(
            mean { it.days }, mean { it.series }, mean { it.heavy },
            mean { it.volumeKg }, mean { it.timeSec }, mean { it.cardioSec },
        )
    }

    // Básicos.
    fun bests(week: LocalDate) = setsOf(week).groupBy { it.exerciseId }
        .mapValues { Metric.ONE_REP_MAX.ofSession(it.value) }
    val weekly = if (compared) base.associateWith(::bests) else emptyMap()
    val lifts = if (!compared) emptyList() else setsOf(start).groupBy { it.exerciseId }
        .mapNotNull { (id, sets) ->
            val exercise = exercises[id]?.takeIf { it.category.liftable } ?: return@mapNotNull null
            val best = bestSet(sets, Metric.ONE_REP_MAX) ?: return@mapNotNull null
            val before = base.mapNotNull { weekly.getValue(it)[id] }
            if (before.isEmpty()) return@mapNotNull null
            val lift = Lift(id, exercise.name, Metric.ONE_REP_MAX.of(best)!!, before.average(), best)
            Triple(lift, exercise.mechanic == Mechanic.COMPOUND, sets.bySeries().size)
        }
        .sortedWith(
            compareByDescending<Triple<Lift, Boolean, Int>> { it.second }.thenByDescending { it.third }
                .thenBy { it.first.name },
        )
        .take(MAX_LIFTS).map { it.first }
        .let { chosen ->
            val featured = chosen.maxByOrNull { it.ratio }
            if (featured == null) chosen else listOf(featured) + (chosen - featured)
        }
    val strength = if (lifts.isEmpty()) null else lifts.map { it.ratio }.average()

    // Marcas.
    val history = work.groupBy { it.exerciseId }
    val marks = setsOf(start).map { it.exerciseId }.distinct()
        .mapNotNull { id ->
            val exercise = exercises[id]?.takeIf { it.category.liftable } ?: return@mapNotNull null
            val all = history.getValue(id)
            val (before, now) = all.partition { it.date < start }
            if (before.distinctBy { it.workoutId }.size < 2) return@mapNotNull null
            val metric = if (all.all { (it.weightKg ?: 0.0) <= 0 }) Metric.REPS else Metric.ONE_REP_MAX
            val best = bestSet(now, metric) ?: return@mapNotNull null
            val old = bestSet(before, metric) ?: return@mapNotNull null
            val gain = metric.of(best)!! / metric.of(old)!!
            if (gain <= 1 + EPSILON) null
            else Triple(Mark(id, exercise.name, metric, best, old), exercise.mechanic == Mechanic.COMPOUND, gain)
        }
        .sortedWith(compareByDescending<Triple<Mark, Boolean, Double>> { it.second }.thenByDescending { it.third })
        .map { it.first }

    // Músculos.
    fun perMuscle(sets: List<WeekSet>) = muscleSets(sets.bySeries().map { it.first().muscle to it.first().secondary })
    val now = perMuscle(setsOf(start))
    val before = if (compared) perMuscle(base.flatMap(::setsOf)) else emptyMap()
    val muscles = (now.keys + before.keys)
        .map { MuscleCount(it, now[it] ?: 0.0, if (compared) (before[it] ?: 0.0) / base.size else null) }
        .sortedWith(compareByDescending<MuscleCount> { it.sets }.thenByDescending { it.average ?: 0.0 })
    val lagging = muscles
        .filter { m -> m.average != null && m.average >= 4 && m.sets <= 0.6 * m.average + EPSILON }
        .sortedByDescending { it.average!! - it.sets }

    val weight = if (input.goal == UserGoal.WEIGHT_LOSS) weightTrend(input.weights, start) else null
    val trained = variety(start)
    val days = current.days.toInt()

    val kind = when {
        dates.first() >= start -> WeekKind.FIRST
        !compared -> if (comeback != null) WeekKind.BACK else WeekKind.SECOND
        else -> {
            val score = score(input, current, average!!, strength, trained.count { it.done }) {
                base.map { week -> variety(week).count { it.done } }.average()
            }
            val newMark = input.goal == UserGoal.STRENGTH && marks.any { it.metric == Metric.ONE_REP_MAX }
            when {
                score >= STRONG_SCORE - EPSILON -> WeekKind.STRONG
                score >= USUAL_SCORE - EPSILON || newMark -> WeekKind.USUAL
                else -> WeekKind.SOFT
            }
        }
    }
    val breakDays = comeback?.takeIf { kind == WeekKind.BACK }?.let { (a, b) -> ChronoUnit.DAYS.between(a, b).toInt() }

    val grid = (SHOWN_WEEKS - 1 downTo 0).map { start.minusWeeks(it.toLong()) }.map { TrainedWeek(it, daysOf(it)) }
    val streak = input.weeklyDays?.takeIf { it > 0 }?.let { goal ->
        generateSequence(start) { it.minusWeeks(1) }.takeWhile { daysOf(it).size >= goal }.count()
    } ?: 0

    fun rezagado(): WeekTip? = lagging.firstOrNull()?.let { m ->
        WeekTip.Lagging(m.muscle, m.sets, m.average!!, max(2, ((m.average - m.sets) / 2).roundToInt()))
    }
    fun strengthTip(): WeekTip {
        val stalled = lifts.firstOrNull { lift ->
            val last = weekly[start.minusWeeks(1)]?.get(lift.exerciseId) ?: return@firstOrNull false
            val old = weekly[start.minusWeeks(2)]?.get(lift.exerciseId) ?: return@firstOrNull false
            max(last, lift.oneRepMaxKg) <= old * 1.01 + EPSILON
        }
        val usual = average!!.heavy
        return when {
            stalled != null -> WeekTip.Stalled(
                stalled.name, stalled.oneRepMaxKg, stalled.best.weightKg!!, stalled.best.reps!!.toInt(),
            )
            current.heavy < 0.8 * usual - EPSILON -> WeekTip.MoreHeavy(current.heavy.toInt(), usual)
            else -> rezagado() ?: WeekTip.KeepGoing(days)
        }
    }
    val tip = when (kind) {
        WeekKind.BACK -> WeekTip.EaseBack(breakDays!!)
        WeekKind.FIRST, WeekKind.SECOND -> WeekTip.FirstSteps
        WeekKind.SOFT -> WeekTip.Return(average!!.days.roundToInt())
        else -> when (input.goal) {
            UserGoal.STRENGTH -> strengthTip()
            UserGoal.HYPERTROPHY -> rezagado()
                ?: if (current.series > 1.4 * average!!.series + EPSILON) {
                    WeekTip.EaseOff(current.series.toInt(), average.series)
                } else {
                    WeekTip.KeepGoing(days)
                }
            UserGoal.WEIGHT_LOSS -> if (strength != null && strength < 0.97) WeekTip.KeepStrength
            else WeekTip.Again(days, strength != null)
            UserGoal.HEALTH, null -> listOf(
                VarietyKind.CORE, VarietyKind.LEGS, VarietyKind.PUSH, VarietyKind.PULL, VarietyKind.CARDIO,
            ).firstOrNull { kind -> trained.none { it.kind == kind && it.done } }
                ?.let { WeekTip.Missing(it) } ?: WeekTip.Again(days, false)
        }
    }

    val metric = when (input.goal) {
        UserGoal.STRENGTH ->
            if (current.heavy == 0.0 && previous.all { it.heavy == 0.0 }) WeekMetric.SERIES else WeekMetric.HEAVY
        UserGoal.HYPERTROPHY -> WeekMetric.SERIES
        UserGoal.WEIGHT_LOSS -> WeekMetric.DAYS
        UserGoal.HEALTH, null -> WeekMetric.MINUTES
    }
    val (hasLead, hasSecond) = when (input.goal) {
        UserGoal.STRENGTH -> lifts.isNotEmpty() to marks.isNotEmpty()
        UserGoal.HYPERTROPHY -> muscles.isNotEmpty() to lagging.isNotEmpty()
        UserGoal.WEIGHT_LOSS -> (weight != null) to (strength != null)
        UserGoal.HEALTH, null -> true to trained.any { it.done }
    }

    val walked = weekSteps(start, input.steps)

    return WeekSummary(
        start = start,
        goal = input.goal,
        weeklyDays = input.weeklyDays,
        level = input.level,
        kind = kind,
        breakDays = breakDays,
        returnedThisWeek = comeback != null && comeback.second >= start,
        current = current,
        previous = previous,
        average = average,
        metric = metric,
        lifts = lifts,
        strength = strength,
        marks = marks,
        muscles = muscles,
        lagging = lagging,
        weight = weight,
        variety = trained.sortedWith(compareByDescending<Variety> { it.done }.thenByDescending { it.series }),
        lastWeekTypes = if (compared) variety(start.minusWeeks(1)).count { it.done } else null,
        grid = grid,
        streak = streak,
        tip = tip,
        steps = walked,
        stories = listOfNotNull(
            WeekStory.COVER,
            WeekStory.WEEK,
            WeekStory.LEAD.takeIf { hasLead },
            WeekStory.SECOND.takeIf { hasSecond },
            WeekStory.STEPS.takeIf { walked != null },
            WeekStory.ADVICE,
            WeekStory.SHARE,
        ),
    )
}

/** Null con menos de 4 días con datos; las semanas de antes que no lleguen tampoco cuentan. */
fun weekSteps(start: LocalDate, data: Map<LocalDate, Long>): WeekSteps? {
    fun days(week: LocalDate) = (0L..6L).map { week.plusDays(it) }.map { DaySteps(it, data[it]) }
    fun mean(days: List<DaySteps>) = days.mapNotNull { it.steps }.takeIf { it.size >= MIN_STEP_DAYS }?.average()
    val days = days(start)
    val average = mean(days) ?: return null
    val before = (1..BASE_WEEKS).mapNotNull { mean(days(start.minusWeeks(it.toLong()))) }
    val usual = if (before.size >= MIN_BASE) before.average().roundToLong() else null
    return WeekSteps(days, average.roundToLong(), usual, before.size)
}

/** La nota de la semana frente a la media; solo decide el titular y nunca se enseña. */
private fun score(
    input: WeekInput, current: WeekFigures, average: WeekFigures,
    strength: Double?, types: Int, usualTypes: () -> Double,
): Double {
    fun ratio(value: Double, usual: Double) = if (usual > 0) (value / usual).coerceIn(0.0, 2.0) else null
    val met = input.weeklyDays != null && current.days >= input.weeklyDays
    val days = ratio(current.days, average.days).let { if (met) max(it ?: 1.0, 1.0) else it }
    val rm = strength?.let { (1 + (it - 1) * 5).coerceIn(0.0, 2.0) }
    val parts = when (input.goal) {
        UserGoal.STRENGTH -> listOf(rm to 0.4, ratio(current.heavy, average.heavy) to 0.3, days to 0.3)
        UserGoal.HYPERTROPHY -> listOf(
            ratio(current.series, average.series) to 0.6,
            ratio(current.volumeKg, average.volumeKg) to 0.2,
            days to 0.2,
        )
        UserGoal.WEIGHT_LOSS ->
            listOf(days to 0.5, ratio(current.timeSec, average.timeSec) to 0.2, rm?.coerceAtMost(1.0) to 0.3)
        UserGoal.HEALTH, null -> listOf(
            days to 0.5,
            ratio(current.timeSec, average.timeSec) to 0.3,
            ratio(types.toDouble(), usualTypes()) to 0.2,
        )
    }.mapNotNull { (value, weight) -> value?.let { it to weight } }
    return if (parts.isEmpty()) 1.0 else parts.sumOf { it.first * it.second } / parts.sumOf { it.second }
}

private fun weightTrend(all: List<Weighing>, start: LocalDate): WeightTrend? {
    val from = start.minusWeeks(SHOWN_WEEKS - 1L)
    val points = all.filter { it.date >= from && it.date <= start.plusDays(6) }.sortedBy { it.date }
    val weeks = (0L until SHOWN_WEEKS).map { i ->
        val week = from.plusWeeks(i)
        val values = points.filter { it.date >= week && it.date < week.plusWeeks(1) }.map { it.kg }
        WeightWeek(week, if (values.isEmpty()) null else values.average())
    }
    val current = weeks.last().kg ?: return null
    val last = weeks.dropLast(1).lastOrNull { it.kg != null } ?: return null
    val rate = (current - last.kg!!) / last.kg / ChronoUnit.WEEKS.between(last.start, start)
    val change = when {
        abs(rate) < 0.003 -> WeightChange.SAME
        rate < -0.01 -> WeightChange.DOWN_FAST
        rate < 0 -> WeightChange.DOWN
        else -> WeightChange.UP
    }
    return WeightTrend(weeks, points, current, points.count { it.date >= start }, change)
}
