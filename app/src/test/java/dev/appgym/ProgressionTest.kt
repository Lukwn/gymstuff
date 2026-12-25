package dev.appgym

import dev.appgym.domain.Advice
import dev.appgym.domain.Calc
import dev.appgym.domain.Effort
import dev.appgym.domain.Muscle
import dev.appgym.domain.MuscleWeek
import dev.appgym.domain.RepRange
import dev.appgym.domain.SeriesMark
import dev.appgym.domain.SetValues
import dev.appgym.domain.inferredStep
import dev.appgym.domain.longestBreak
import dev.appgym.domain.muscleWeeks
import dev.appgym.domain.seriesMarks
import dev.appgym.domain.stall
import dev.appgym.domain.stallMuted
import dev.appgym.domain.suggest
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private data class Logged(
    override val weightKg: Double? = null,
    override val reps: Double? = null,
    override val timeSec: Int? = null,
    override val distanceM: Double? = null,
    override val effort: Int? = null,
    override val setGroup: Int? = null,
) : SetValues

private fun s(weight: Double?, reps: Int, group: Int? = null) = Logged(weight, reps.toDouble(), setGroup = group)
private fun warmup(weight: Double, reps: Int) = Logged(weight, reps.toDouble(), effort = Effort.WARMUP.value)

private val range = RepRange(8, 10)

/** La primera serie que toca tras una sola sesión con una sola serie. */
private fun next(weight: Double?, reps: Int, step: Double = 5.0, breakDays: Int = 0, on: RepRange = range) =
    suggest(0, listOf(listOf(s(weight, reps))), on, step, breakDays)!!

class ProgressionTest {
    @Test
    fun `reads rep ranges from targets`() {
        mapOf(
            "3x8-10" to RepRange(8, 10), "3 × 12" to RepRange(12, 12), "5x5" to RepRange(5, 5),
            "3x8 - 10" to RepRange(8, 10), "3x8–10" to RepRange(8, 10), "3x8 a 10" to RepRange(8, 10),
            "3x8-10 RIR 2" to RepRange(8, 10), "3x10 reps" to RepRange(10, 10), "3x8 por brazo" to RepRange(8, 8),
            "3x8-10, lento" to RepRange(8, 10), "3x5 @100" to RepRange(5, 5),
        ).forEach { (target, expected) -> assertEquals(target, expected, Calc.targetReps(target)) }
    }

    @Test
    fun `ignores targets that are not a rep range`() {
        listOf(
            "", "al fallo", "3xfallo", "3x30 s", "3x30s", "3x1 min", "3x1min", "3x20 seg", "3x400 m", "3x10/8/6",
            "3x10, 8, 6", "3x10-8-6", "3x10+", "3x12-8", "3x0", "3x8,5",
        ).forEach { assertNull(it, Calc.targetReps(it)) }
    }

    @Test
    fun `marks a group by its weakest arm and a drop set by its first part`() {
        val arms = listOf(s(40.0, 9, group = 1), s(40.0, 8, group = 1), s(40.0, 7, group = 2), s(30.0, 5, group = 2))
        assertEquals(listOf(SeriesMark(40.0, 8.0), SeriesMark(40.0, 7.0)), seriesMarks(arms))
    }

    @Test
    fun `goes up when the top is reached and adds a rep elsewhere`() {
        val last = listOf(listOf(s(95.0, 10), s(95.0, 9), s(95.0, 8)))
        val got = (0..2).map { suggest(it, last, range, 5.0, 0)!! }
        assertEquals(listOf(100.0, 95.0, 95.0), got.map { it.weightKg })
        assertEquals(listOf(8, 10, 9), got.map { it.reps })
        assertEquals(listOf(Advice.UP, Advice.MORE_REPS, Advice.MORE_REPS), got.map { it.advice })
        assertEquals(listOf(1, 2, 3), got.map { it.series })
    }

    @Test
    fun `waits two extra reps before a big jump`() {
        val wait = next(35.0, 10)
        assertEquals(Advice.WAIT_TO_UP, wait.advice)
        assertEquals(35.0, wait.weightKg!!, 0.0)
        assertEquals(11, wait.reps)
        assertEquals(12, wait.goal)
        val up = next(35.0, 12)
        assertEquals(Advice.UP, up.advice)
        assertEquals(40.0, up.weightKg!!, 0.0)
        assertEquals(8, up.reps)
    }

    @Test
    fun `goes down only after three sessions below the range`() {
        val low = listOf(s(75.0, 9))
        val on = RepRange(10, 11)
        val three = suggest(0, listOf(low, low, low), on, 2.5, 0)!!
        assertEquals(Advice.DOWN, three.advice)
        assertEquals(72.5, three.weightKg!!, 0.0)
        assertEquals(10, three.reps)
        val two = suggest(0, listOf(low, low), on, 2.5, 0)!!
        assertEquals(Advice.BELOW_RANGE, two.advice)
        assertEquals(75.0, two.weightKg!!, 0.0)
        assertEquals(10, two.reps)
        assertEquals(Advice.BELOW_RANGE, suggest(0, listOf(low, low, listOf(s(70.0, 9))), on, 2.5, 0)!!.advice)
    }

    @Test
    fun `a warmup does not shift the series`() {
        val got = suggest(1, listOf(listOf(warmup(40.0, 10), s(95.0, 10), s(95.0, 8))), range, 5.0, 0)!!
        assertEquals(2, got.series)
        assertEquals(9, got.reps)
    }

    @Test
    fun `both arms belong to the same series`() {
        val last = listOf(listOf(s(40.0, 9, group = 1), s(40.0, 8, group = 1), s(40.0, 10)))
        val got = suggest(1, last, range, 2.5, 0)!!
        assertEquals(1, got.series)
        assertEquals(8, got.lastReps)
        assertEquals(9, got.reps)
    }

    @Test
    fun `bodyweight only counts reps`() {
        assertEquals(Triple(null, 8, Advice.BELOW_RANGE), next(null, 7).let { Triple(it.weightKg, it.reps, it.advice) })
        assertEquals(Triple(null, 10, Advice.MORE_REPS), next(0.0, 9).let { Triple(it.weightKg, it.reps, it.advice) })
        assertEquals(Triple(null, 11, Advice.AT_TOP), next(null, 10).let { Triple(it.weightKg, it.reps, it.advice) })
        assertEquals(Advice.HOLD to 9, next(null, 9, breakDays = 14).let { it.advice to it.reps })
        assertEquals(Advice.COMEBACK to 10, next(null, 13, breakDays = 28).let { it.advice to it.reps })
    }

    @Test
    fun `a break holds and a long one steps back`() {
        assertEquals(Advice.MORE_REPS, next(95.0, 9, breakDays = 13).advice)
        listOf(14, 27).forEach { days ->
            val held = next(95.0, 10, breakDays = days)
            assertEquals(Triple(95.0, 10, Advice.HOLD), Triple(held.weightKg, held.reps, held.advice))
        }
        val back = next(95.0, 12, breakDays = 28)
        assertEquals(Triple(85.0, 10, Advice.COMEBACK), Triple(back.weightKg, back.reps, back.advice))
        assertEquals(5.0, next(5.0, 9, breakDays = 28).weightKg!!, 0.0)
    }

    @Test
    fun `stays quiet without a matching series or reps`() {
        assertNull(suggest(1, listOf(listOf(s(95.0, 10))), range, 5.0, 0))
        assertNull(suggest(0, emptyList(), range, 5.0, 0))
        assertNull(suggest(0, listOf(listOf(Logged(weightKg = 95.0))), range, 5.0, 0))
    }

    @Test
    fun `infers the step from weights used more than once`() {
        fun day(vararg w: Double) = w.map { s(it, 8) }
        assertEquals(5.0, inferredStep(List(2) { day(40.0, 45.0, 55.0) })!!, 0.0)
        assertEquals(2.5, inferredStep(List(2) { day(40.0, 42.5, 47.5) } + listOf(day(43.0)))!!, 0.0)
        assertEquals(2.5, inferredStep(List(2) { day(40.0, 40.2, 42.7) })!!, 0.0)
        assertNull(inferredStep(List(2) { day(40.0, 45.0) }))
        assertNull(inferredStep(listOf(day(40.0, 45.0, 50.0))))
        assertNull(inferredStep(List(30) { day(20.0) } + List(2) { day(40.0, 45.0, 50.0) }))
    }

    @Test
    fun `finds the longest break, also one already ended`() {
        val from = LocalDate.of(2026, 11, 1)
        val to = from.plusDays(30)
        assertEquals(30, longestBreak(emptyList(), from, to))
        assertEquals(20, longestBreak(listOf(from.plusDays(20), from.plusDays(25), from.minusDays(50)), from, to))
        assertEquals(10, longestBreak((1L..2L).map { from.plusDays(it * 10) }, from, to))
    }

    private val start: LocalDate = LocalDate.of(2026, 1, 5)

    /** Una sesión por semana. */
    private fun weekly(sessions: List<List<Logged>>) = sessions.mapIndexed { i, sets -> start.plusWeeks(i.toLong()) to sets }
    private fun check(
        sessions: List<Pair<LocalDate, List<Logged>>>, after: Long = 1, trained: List<LocalDate> = sessions.map { it.first },
    ) = stall(sessions, trained, sessions.last().first.plusDays(after))
    private val flat = List(8) { listOf(s(40.0, 9), s(40.0, 8)) }

    @Test
    fun `a flat stretch is a stall and keeps the first best set`() {
        val got = check(weekly(flat))!!
        assertEquals(flat.first().first(), got.best)
        assertNull(check(weekly(flat.take(7))))
    }

    @Test
    fun `an improvement in strength or volume is not a stall`() {
        assertNull(check(weekly(flat.dropLast(1) + listOf(listOf(s(42.5, 9))) )))
        assertNull(check(weekly(flat.dropLast(1) + listOf(flat[0] + s(40.0, 8)))))
    }

    @Test
    fun `two bad days after improving are not a stall`() {
        val better = listOf(s(45.0, 9), s(45.0, 8))
        val bad = listOf(s(40.0, 6))
        assertNull(check(weekly(flat.take(4) + listOf(better, better, bad, bad))))
    }

    @Test
    fun `breaks, short stretches and parked exercises are not stalls`() {
        val gap = weekly(flat).mapIndexed { i, (date, sets) -> (if (i >= 4) date.plusWeeks(3) else date) to sets }
        assertNull(check(gap))
        // Las mismas semanas sin este ejercicio, pero entrenando otros.
        assertNotNull(check(gap, trained = List(11) { start.plusWeeks(it.toLong()) }))
        assertNull(check(flat.mapIndexed { i, sets -> start.plusDays(i * 3L) to sets }))
        assertNull(check(flat.mapIndexed { i, sets -> start.plusDays(i * 18L) to sets }))
        assertNotNull(check(weekly(flat), after = 45))
        assertNull(check(weekly(flat), after = 46))
    }

    @Test
    fun `compares high reps, plain reps and time, but not mixtures`() {
        assertNotNull(check(weekly(List(8) { listOf(s(20.0, 25)) })))
        assertNull(check(weekly(List(7) { listOf(s(20.0, 25)) } + listOf(listOf(s(20.0, 26))))))
        assertNotNull(check(weekly(List(8) { listOf(s(null, 12)) })))
        assertNull(check(weekly(List(7) { listOf(s(null, 12)) } + listOf(listOf(s(null, 13))))))
        assertNotNull(check(weekly(List(8) { listOf(Logged(timeSec = 60)) })))
        assertNull(check(weekly(List(7) { listOf(Logged(timeSec = 60)) } + listOf(listOf(Logged(timeSec = 70))))))
        assertNull(check(weekly(List(7) { listOf(s(null, 12)) } + listOf(listOf(s(20.0, 12))))))
        assertNull(check(weekly(List(8) { listOf(Logged(weightKg = 20.0, timeSec = 60)) })))
    }

    @Test
    fun `a muted stall stays quiet for four sessions`() {
        assertEquals(false, stallMuted(null, listOf(1L)))
        assertEquals(true, stallMuted(10L, listOf(5L, 11L, 12L, 13L)))
        assertEquals(false, stallMuted(10L, listOf(11L, 12L, 13L, 14L)))
    }

    @Test
    fun `weekly series against the average of the previous weeks`() {
        val today = LocalDate.of(2026, 12, 25) // viernes
        fun on(date: LocalDate) = Triple(date, Muscle.CHEST, listOf(Muscle.TRICEPS))
        val sunday = LocalDate.of(2026, 12, 20)
        val series = listOf(on(today), on(sunday), on(today.plusDays(1)))
        assertEquals(
            listOf(MuscleWeek(Muscle.CHEST, 1.0, 1.0), MuscleWeek(Muscle.TRICEPS, 0.5, 0.5)),
            muscleWeeks(series, today, 1),
        )
        assertEquals(
            listOf(MuscleWeek(Muscle.CHEST, 2.0, null), MuscleWeek(Muscle.TRICEPS, 1.0, null)),
            muscleWeeks(series, today, 7),
        )
        val old = listOf(Triple(today.minusWeeks(6), Muscle.LATS, emptyList<Muscle>()), on(today.minusWeeks(2)))
        assertEquals(
            listOf(MuscleWeek(Muscle.CHEST, 0.0, 0.25), MuscleWeek(Muscle.TRICEPS, 0.0, 0.125)),
            muscleWeeks(old, today, 1),
        )
    }
}
