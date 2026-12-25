package dev.appgym.domain

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Cálculos de estadísticas. Los primeros días de semana son ISO: 1 = lunes, 7 = domingo. */

/** Días naturales, con ambos extremos incluidos. */
data class DateRange(val from: LocalDate, val to: LocalDate) {
    operator fun contains(date: LocalDate) = date >= from && date <= to
}

/** Ventanas móviles que terminan hoy. */
enum class Period(val label: String, private val days: Long?) {
    WEEK("7 días", 7),
    MONTH("30 días", 30),
    QUARTER("90 días", 90),
    YEAR("Año", 365),
    ALL("Todo", null);

    /** null = sin límite. */
    fun range(today: LocalDate): DateRange? = days?.let { DateRange(today.minusDays(it - 1), today) }

    /** El tramo de igual duración justo antes; null si no hay con qué comparar. */
    fun previous(today: LocalDate): DateRange? =
        days?.let { DateRange(today.minusDays(2 * it - 1), today.minusDays(it)) }
}

/** Lo que aporta un entreno terminado. Los calentamientos no cuentan. */
data class Session(
    val id: Long,
    val date: LocalDate,
    val durationSec: Long,
    val sets: Int,
    val volumeKg: Double,
    val effortSum: Int,
    val effortCount: Int,
)

val SetValues.isWork: Boolean get() = effort != Effort.WARMUP.value

/** Cada grupo junto, y cada serie sin grupo sola, en el orden en que empiezan. */
fun <T : SetValues> List<T>.bySeries(): List<List<T>> =
    groupBy { s -> s.setGroup?.let { s.workoutExerciseId to it } ?: Any() }.values.toList()

/** Series efectivas: un grupo cuenta una vez. */
fun List<SetValues>.seriesCount(): Int = filter { it.isWork }.bySeries().size

fun sessionOf(id: Long, date: LocalDate, durationSec: Long, sets: List<SetValues>): Session {
    val work = sets.filter { it.isWork }
    val efforts = work.mapNotNull { it.effort }
    return Session(id, date, durationSec, sets.seriesCount(), work.sumOf { Calc.volume(it.weightKg, it.reps) }, efforts.sum(), efforts.size)
}

data class Totals(
    val workouts: Int = 0,
    val sets: Int = 0,
    val volumeKg: Double = 0.0,
    val durationSec: Long = 0,
    /** En la escala de [Effort.value]; null si ninguna serie lo anota. */
    val effort: Double? = null,
)

fun totals(sessions: List<Session>): Totals {
    val rated = sessions.sumOf { it.effortCount }
    return Totals(
        workouts = sessions.size,
        sets = sessions.sumOf { it.sets },
        volumeKg = sessions.sumOf { it.volumeKg },
        durationSec = sessions.sumOf { it.durationSec },
        effort = if (rated > 0) sessions.sumOf { it.effortSum }.toDouble() / rated else null,
    )
}

enum class Bucket { WEEK, MONTH }

/** Por semanas hasta unos tres meses; más allá, por meses. */
fun bucketFor(range: DateRange): Bucket =
    if (ChronoUnit.DAYS.between(range.from, range.to) < 92) Bucket.WEEK else Bucket.MONTH

fun weekStart(date: LocalDate, firstDay: Int): LocalDate =
    date.with(TemporalAdjusters.previousOrSame(DayOfWeek.of(firstDay)))

private fun bucketStart(date: LocalDate, bucket: Bucket, firstDay: Int): LocalDate = when (bucket) {
    Bucket.WEEK -> weekStart(date, firstDay)
    Bucket.MONTH -> date.withDayOfMonth(1)
}

/** Totales de cada semana o mes del rango, incluidos los vacíos, con su fecha de inicio. */
fun grouped(sessions: List<Session>, range: DateRange, bucket: Bucket, firstDay: Int): List<Pair<LocalDate, Totals>> {
    val byStart = sessions.filter { it.date in range }.groupBy { bucketStart(it.date, bucket, firstDay) }
    val unit = if (bucket == Bucket.WEEK) ChronoUnit.WEEKS else ChronoUnit.MONTHS
    return generateSequence(bucketStart(range.from, bucket, firstDay)) { it.plus(1, unit) }
        .takeWhile { it <= range.to }
        .map { it to totals(byStart[it].orEmpty()) }
        .toList()
}

fun weekDays(firstDay: Int): List<DayOfWeek> = List(7) { DayOfWeek.of(firstDay).plus(it.toLong()) }

/** Celdas de un calendario mensual en filas de 7; null = hueco fuera del mes. */
fun monthGrid(month: YearMonth, firstDay: Int): List<LocalDate?> {
    val lead = (month.atDay(1).dayOfWeek.value - firstDay + 7) % 7
    val cells = List<LocalDate?>(lead) { null } + List(month.lengthOfMonth()) { month.atDay(it + 1) }
    return cells + List<LocalDate?>((7 - cells.size % 7) % 7) { null }
}

/** Una rutina y sus días, en orden. */
data class PlanRef(val programId: Long, val dayIds: List<Long>)

/** Rutina y día de un entreno hecho. */
data class DoneRef(val programId: Long?, val dayId: Long?)

/**
 * El día que toca: el siguiente al último entrenado de la rutina usada más recientemente.
 * [done] va del más reciente al más antiguo. Sin historial, el primer día de la primera rutina.
 */
fun suggestedDay(plans: List<PlanRef>, done: List<DoneRef>): Long? {
    val byId = plans.associateBy { it.programId }
    for (d in done) {
        val days = byId[d.programId]?.dayIds ?: continue
        val i = days.indexOf(d.dayId)
        if (i >= 0) return days[(i + 1) % days.size]
    }
    return plans.firstNotNullOfOrNull { it.dayIds.firstOrNull() }
}

/** Magnitudes de un ejercicio: para la evolución y para las marcas. */
enum class Metric(val label: String) {
    ONE_REP_MAX("1RM estimado"),
    WEIGHT("Peso máximo"),
    VOLUME("Volumen"),
    REPS("Repeticiones máx."),
    TIME("Tiempo"),
    DISTANCE("Distancia");

    /** null si la serie no aporta nada a esta magnitud. */
    fun of(set: SetValues): Double? = when (this) {
        ONE_REP_MAX -> set.weightKg?.let { w -> set.reps?.let { Calc.oneRepMax(w, it) } }
        WEIGHT -> set.weightKg
        VOLUME -> Calc.volume(set.weightKg, set.reps)
        REPS -> set.reps
        TIME -> set.timeSec?.toDouble()
        DISTANCE -> set.distanceM
    }?.takeIf { it > 0 }

    /** Valor de una sesión: el volumen se suma; del resto vale la mejor serie. */
    fun ofSession(sets: List<SetValues>): Double? {
        val values = sets.filter { it.isWork }.mapNotNull(::of)
        return if (values.isEmpty()) null else if (this == VOLUME) values.sum() else values.max()
    }
}

/** La serie con la marca; a igualdad, la primera en lograrla si [sets] va por fecha. */
fun <T : SetValues> bestSet(sets: List<T>, metric: Metric): T? =
    sets.filter { it.isWork && metric.of(it) != null }.maxByOrNull { metric.of(it)!! }

/** La serie más pesada de al menos [reps] repeticiones. */
fun <T : SetValues> bestForReps(sets: List<T>, reps: Int): T? =
    bestSet(sets.filter { (it.reps ?: 0.0) >= reps }, Metric.WEIGHT)

private const val DEFAULT_PLANNED_SETS = 3

/** Un ejercicio previsto: su objetivo y sus músculos. */
data class Planned(val target: String, val muscle: Muscle, val secondary: List<Muscle>)

/** Series previstas por músculo, con el reparto de [muscleSets]. */
fun plannedSets(exercises: List<Planned>): Map<Muscle, Double> = muscleSets(
    exercises.flatMap { e -> List(Calc.targetSets(e.target) ?: DEFAULT_PLANNED_SETS) { e.muscle to e.secondary } }
)

private val mainGroups =
    listOf(Muscle.CHEST, Muscle.LATS, Muscle.SHOULDERS, Muscle.QUADRICEPS, Muscle.HAMSTRINGS, Muscle.GLUTES)

/** Grupos principales que se quedan sin trabajo. */
fun missingGroups(sets: Map<Muscle, Double>): List<Muscle> = mainGroups.filter { (sets[it] ?: 0.0) <= 0 }

private const val AVERAGE_WEEKS = 4L

/** Series de un músculo en la semana en curso y media de las anteriores; null sin semanas con que comparar. */
data class MuscleWeek(val muscle: Muscle, val sets: Double, val average: Double?)

/** [series] tiene una entrada por serie efectiva. De más a menos esta semana y luego en la media. */
fun muscleWeeks(series: List<Triple<LocalDate, Muscle, List<Muscle>>>, today: LocalDate, firstDay: Int): List<MuscleWeek> {
    val done = series.filter { it.first <= today }
    val current = weekStart(today, firstDay)
    val first = done.minOfOrNull { it.first } ?: return emptyList()
    val weeks = if (first < current) ChronoUnit.WEEKS.between(weekStart(first, firstDay), current).coerceAtMost(AVERAGE_WEEKS) else 0
    fun sets(range: (LocalDate) -> Boolean) = muscleSets(done.filter { range(it.first) }.map { it.second to it.third })
    val now = sets { it >= current }
    val from = current.minusWeeks(weeks)
    val before = sets { it >= from && it < current }
    return (now.keys + before.keys)
        .map { MuscleWeek(it, now[it] ?: 0.0, if (weeks > 0) (before[it] ?: 0.0) / weeks else null) }
        .sortedWith(compareByDescending<MuscleWeek> { it.sets }.thenByDescending { it.average ?: 0.0 })
}

private val marks = Regex("\\p{Mn}+")

private fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase()

/** Búsqueda sin distinguir mayúsculas ni tildes; una consulta vacía coincide con todo. */
fun matches(query: String, texts: List<String>): Boolean {
    val q = plain(query.trim())
    return q.isEmpty() || texts.any { q in plain(it) }
}
