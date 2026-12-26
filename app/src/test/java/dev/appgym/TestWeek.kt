package dev.appgym

import dev.appgym.domain.Category
import dev.appgym.domain.Mechanic
import dev.appgym.domain.Muscle
import dev.appgym.domain.UserGoal
import dev.appgym.domain.WeekExercise
import dev.appgym.domain.WeekInput
import dev.appgym.domain.WeekSession
import dev.appgym.domain.WeekSet
import dev.appgym.domain.WeekSummary
import dev.appgym.domain.Weighing
import dev.appgym.domain.weekSummary
import java.time.LocalDate

/** Entrenos inventados. Las semanas se cuentan hacia atrás desde la que se resume (0). */
internal class TestWeek(val start: LocalDate = LocalDate.of(2026, 12, 14)) {
    val bench = WeekExercise(1, "Press de banca", Category.STRENGTH, Mechanic.COMPOUND)
    val squat = WeekExercise(2, "Sentadilla", Category.STRENGTH, Mechanic.COMPOUND)
    val pulldown = WeekExercise(3, "Jalón al pecho", Category.STRENGTH, Mechanic.COMPOUND)
    val pullup = WeekExercise(4, "Dominadas", Category.STRENGTH, Mechanic.COMPOUND)
    val run = WeekExercise(5, "Cinta", Category.CARDIO, null)
    val plank = WeekExercise(6, "Plancha", Category.STRENGTH, Mechanic.ISOLATION)

    private val muscles = mapOf(
        1L to Muscle.CHEST, 2L to Muscle.QUADRICEPS, 3L to Muscle.LATS, 4L to Muscle.LATS,
        5L to Muscle.QUADRICEPS, 6L to Muscle.ABDOMINALS,
    )

    val sessions = mutableListOf<WeekSession>()
    val sets = mutableListOf<WeekSet>()
    val weights = mutableListOf<Weighing>()

    fun date(week: Int, day: Int = 0): LocalDate = start.minusWeeks(week.toLong()).plusDays(day.toLong())

    fun session(week: Int, day: Int = 0, minutes: Int = 60): Long {
        val id = sessions.size + 1L
        sessions += WeekSession(id, date(week, day), minutes * 60L)
        return id
    }

    fun add(
        workout: Long, exercise: WeekExercise, count: Int = 1, kg: Double? = null, reps: Double? = null,
        sec: Int? = null, group: Int? = null, effort: Int? = null,
    ) = repeat(count) {
        sets += WeekSet(
            workout, exercise.id, sessions.first { it.workoutId == workout }.date, muscles.getValue(exercise.id),
            workoutExerciseId = workout * 100 + exercise.id, setGroup = group, weightKg = kg, reps = reps,
            timeSec = sec, effort = effort,
        )
    }

    /** Una semana de [days] entrenos con [count] series de [exercise] en cada uno. */
    fun week(
        week: Int, days: Int, exercise: WeekExercise = bench, count: Int = 3, kg: Double? = 80.0,
        reps: Double? = 6.0, minutes: Int = 60,
    ) = repeat(days) { add(session(week, it, minutes), exercise, count, kg, reps) }

    fun input(goal: UserGoal? = null, weeklyDays: Int? = null) = WeekInput(
        start, sessions, sets, listOf(bench, squat, pulldown, pullup, run, plank), weights, goal, weeklyDays,
    )

    fun summary(goal: UserGoal? = null, weeklyDays: Int? = null): WeekSummary =
        weekSummary(input(goal, weeklyDays))!!
}
