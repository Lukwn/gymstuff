package dev.appgym.data.export

import dev.appgym.data.db.BodyMeasure
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Note
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.db.WorkoutFull
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.DateRange
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureUnit
import dev.appgym.domain.Metric
import dev.appgym.domain.Muscle
import dev.appgym.domain.Period
import dev.appgym.domain.Records
import dev.appgym.domain.Session
import dev.appgym.domain.Totals
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.bestSet
import dev.appgym.domain.bySeries
import dev.appgym.domain.isWork
import dev.appgym.domain.muscleSets
import dev.appgym.domain.seriesCount
import dev.appgym.domain.sessionOf
import dev.appgym.domain.totals
import java.time.LocalDate

/** Un ejercicio de un entreno, con sus series ya ordenadas. */
class LoggedExercise(val entry: WorkoutExercise, val exercise: Exercise, val sets: List<WorkoutSet>) {
    /** Número de cada serie como en la pantalla del entreno; null en los calentamientos. */
    fun seriesNumbers(): List<Int?> {
        val groups = HashMap<Int, Int>()
        var count = 0
        return sets.map { set ->
            val group = set.setGroup
            when {
                !set.isWork -> null
                group == null -> ++count
                else -> groups.getOrPut(group) { ++count }
            }
        }
    }
}

class LoggedWorkout(val workout: Workout, val exercises: List<LoggedExercise>) {
    val done = workout.status == WorkoutStatus.DONE
    val date: LocalDate = Fmt.localDate(workout.startedAt)

    /** Cifras propias, también las de un entreno en curso. */
    val session: Session =
        sessionOf(workout.id, date, workout.durationSec ?: 0, exercises.flatMap { it.sets })
}

/** Lo hecho con un ejercicio en los entrenos terminados. */
class ExerciseSummary(
    val exercise: Exercise,
    val sessions: Int,
    val series: Int,
    val volumeKg: Double,
    val records: Records,
    val best: WorkoutSet?,
    /** 1RM estimado de la primera y de la última sesión que permiten calcularlo. */
    val firstOneRepMax: Double?,
    val lastOneRepMax: Double?,
    val last: LocalDate,
)

/** Lo que se exporta, ya filtrado. null = no se ha pedido incluirlo. */
class History(
    val workouts: List<WorkoutFull>,        // del más antiguo al más reciente, sin PLANNED
    val programs: Map<Long, String>,        // id → nombre de la rutina
    val period: Period, val today: LocalDate, val now: Long,
    val unit: WeightUnit, val firstDayOfWeek: Int,
    val workoutNotes: Boolean,              // notas de entrenos, ejercicios y series
    val measures: List<BodyMeasure>?, val notes: List<Note>?,
) {
    /** Lo que se lista: los terminados y los que están en curso y ya tienen series. */
    val log: List<LoggedWorkout> by lazy {
        workouts.mapNotNull { full ->
            val exercises = full.exercises.mapNotNull { row ->
                if (row.unsorted.isEmpty()) null else LoggedExercise(row.entry, row.exercise, row.sets)
            }
            if (full.workout.status == WorkoutStatus.DONE || exercises.isNotEmpty()) LoggedWorkout(full.workout, exercises)
            else null
        }
    }

    val range: DateRange by lazy {
        period.range(today)
            ?: DateRange(log.minOfOrNull { it.date } ?: today, maxOf(today, log.maxOfOrNull { it.date } ?: today))
    }

    val sessions: List<Session> by lazy { log.filter { it.done }.map { it.session } }

    val totals: Totals by lazy { totals(sessions) }

    /** De más a menos series. */
    val summaries: List<ExerciseSummary> by lazy {
        class Days(val exercise: Exercise) {
            val sessions = ArrayList<Pair<LocalDate, List<WorkoutSet>>>()
        }
        val byExercise = LinkedHashMap<Long, Days>()
        log.filter { it.done }.forEach { workout ->
            // El mismo ejercicio puede salir dos veces en un entreno: es una sola sesión.
            workout.exercises.groupBy { it.exercise.id }.forEach { (id, rows) ->
                val work = rows.flatMap { it.sets }.filter { it.isWork }
                if (work.isNotEmpty()) byExercise.getOrPut(id) { Days(rows.first().exercise) }.sessions += workout.date to work
            }
        }
        byExercise.values.map { days ->
            val all = days.sessions.flatMap { it.second }
            val maxes = days.sessions.mapNotNull { Metric.ONE_REP_MAX.ofSession(it.second) }
            ExerciseSummary(
                exercise = days.exercise,
                sessions = days.sessions.size,
                series = days.sessions.sumOf { it.second.seriesCount() },
                volumeKg = Metric.VOLUME.ofSession(all) ?: 0.0,
                records = Records.of(all),
                best = listOf(Metric.ONE_REP_MAX, Metric.WEIGHT, Metric.REPS, Metric.TIME, Metric.DISTANCE)
                    .firstNotNullOfOrNull { bestSet(all, it) },
                firstOneRepMax = maxes.firstOrNull(),
                lastOneRepMax = maxes.lastOrNull(),
                last = days.sessions.last().first,
            )
        }.sortedWith(compareByDescending<ExerciseSummary> { it.series }.thenBy { it.exercise.name.lowercase() })
    }

    val muscles: Map<Muscle, Double> by lazy {
        muscleSets(
            log.filter { it.done }.flatMap { workout ->
                workout.exercises.flatMap { row ->
                    val series = row.sets.filter { it.isWork }.bySeries().size
                    List(series) { row.exercise.muscle to row.exercise.secondary }
                }
            }
        )
    }

    /** Ejercicios que aparecen, en orden de aparición. */
    val exercises: List<Exercise> by lazy {
        log.asSequence().flatMap { it.exercises }.map { it.exercise }.distinctBy { it.id }.toList()
    }

    fun measureValue(m: BodyMeasure): Double = if (m.type.unit == MeasureUnit.WEIGHT) m.value * unit.perKg else m.value

    fun measureUnit(m: BodyMeasure): String = when (m.type.unit) {
        MeasureUnit.WEIGHT -> unit.label
        MeasureUnit.LENGTH -> "cm"
        MeasureUnit.PERCENT -> "%"
    }
}

/** Esfuerzo percibido; null si no se anotó o si es un calentamiento. */
internal val WorkoutSet.rating: Effort? get() = Effort.of(effort)?.takeIf { it != Effort.WARMUP }

/** Sin los caracteres que XML 1.0 no admite y con saltos de línea LF. */
internal fun validText(text: String): String {
    val out = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            c == '\r' -> {
                out.append('\n')
                if (text.getOrNull(i + 1) == '\n') i++
            }
            c.isHighSurrogate() && text.getOrNull(i + 1)?.isLowSurrogate() == true -> {
                out.append(c).append(text[i + 1])
                i++
            }
            c.isSurrogate() || c == '\uFFFE' || c == '\uFFFF' || (c < ' ' && c != '\t' && c != '\n') -> Unit
            else -> out.append(c)
        }
        i++
    }
    return out.toString()
}
