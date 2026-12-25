package dev.appgym

import dev.appgym.domain.Bucket
import dev.appgym.domain.DateRange
import dev.appgym.domain.DoneRef
import dev.appgym.domain.Effort
import dev.appgym.domain.Metric
import dev.appgym.domain.Muscle
import dev.appgym.domain.Period
import dev.appgym.domain.PlanRef
import dev.appgym.domain.Planned
import dev.appgym.domain.SetValues
import dev.appgym.domain.Totals
import dev.appgym.domain.bestForReps
import dev.appgym.domain.bestSet
import dev.appgym.domain.bucketFor
import dev.appgym.domain.bySeries
import dev.appgym.domain.grouped
import dev.appgym.domain.matches
import dev.appgym.domain.missingGroups
import dev.appgym.domain.monthGrid
import dev.appgym.domain.plannedSets
import dev.appgym.domain.seriesCount
import dev.appgym.domain.sessionOf
import dev.appgym.domain.suggestedDay
import dev.appgym.domain.totals
import dev.appgym.domain.weekDays
import dev.appgym.domain.weekStart
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private data class TestSet(
    override val weightKg: Double? = null,
    override val reps: Double? = null,
    override val timeSec: Int? = null,
    override val distanceM: Double? = null,
    override val effort: Int? = null,
    override val workoutExerciseId: Long = 1,
    override val setGroup: Int? = null,
) : SetValues

class StatsTest {
    private val day = LocalDate.of(2026, 12, 25)
    private val warmup = TestSet(200.0, 20.0, effort = Effort.WARMUP.value)

    private fun session(date: LocalDate, vararg sets: SetValues) = sessionOf(1, date, 600, sets.toList())

    @Test
    fun periodsDoNotOverlapAndHaveEqualLength() {
        assertEquals(DateRange(LocalDate.of(2026, 12, 19), day), Period.WEEK.range(day))
        assertEquals(DateRange(LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 18)), Period.WEEK.previous(day))
        assertEquals(DateRange(LocalDate.of(2025, 12, 7), LocalDate.of(2026, 1, 5)), Period.MONTH.previous(LocalDate.of(2026, 2, 4)))
        assertNull(Period.ALL.range(day))
        assertNull(Period.ALL.previous(day))
    }

    @Test
    fun emptyDataGivesZeroTotals() {
        assertEquals(Totals(), totals(emptyList()))
        assertNull(Metric.WEIGHT.ofSession(emptyList()))
        assertNull(bestSet(emptyList<TestSet>(), Metric.WEIGHT))
    }

    @Test
    fun equalSetsWithoutGroupStayApart() {
        val set = TestSet(40.0, 9.0)
        assertEquals(listOf(listOf(set), listOf(set)), listOf(set, set).bySeries())
    }

    @Test
    fun groupsAreLocalToTheirExercise() {
        val sets = listOf(
            TestSet(40.0, 9.0, setGroup = 1), TestSet(40.0, 8.0, setGroup = 1),
            TestSet(20.0, 9.0, workoutExerciseId = 2, setGroup = 1),
        )
        assertEquals(listOf(2, 1), sets.bySeries().map { it.size })
    }

    @Test
    fun aGroupCountsAsOneSeriesButAddsAllItsVolume() {
        val sets = arrayOf(
            warmup.copy(setGroup = 2), warmup.copy(setGroup = 2),
            TestSet(40.0, 9.0, setGroup = 1), TestSet(40.0, 9.0, setGroup = 1), TestSet(40.0, 5.0),
        )
        assertEquals(2, sets.toList().seriesCount())
        val s = session(day, *sets)
        assertEquals(2, s.sets)
        assertEquals(920.0, s.volumeKg, 1e-9)
    }

    @Test
    fun warmupsDoNotCount() {
        val s = session(day, warmup, TestSet(50.0, 10.0, effort = Effort.HIGH.value), TestSet(50.0, 8.0))
        assertEquals(2, s.sets)
        assertEquals(900.0, s.volumeKg, 1e-9)
        assertEquals(4.0, totals(listOf(s)).effort!!, 1e-9)
        assertEquals(50.0, Metric.WEIGHT.ofSession(listOf(warmup, TestSet(50.0, 8.0)))!!, 1e-9)
        assertNull(Metric.REPS.ofSession(listOf(warmup)))
        assertNull(bestForReps(listOf(warmup), 1))
    }

    @Test
    fun weekStartHonoursFirstDayAcrossYears() {
        val newYear = LocalDate.of(2027, 1, 1)
        assertEquals(LocalDate.of(2026, 12, 28), weekStart(newYear, 1))
        assertEquals(LocalDate.of(2026, 12, 27), weekStart(newYear, 7))
        assertEquals(DayOfWeek.SUNDAY, weekDays(7).first())
        assertEquals(DayOfWeek.SATURDAY, weekDays(7).last())
    }

    @Test
    fun groupingKeepsEmptyBucketsAcrossYears() {
        val range = DateRange(LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 10))
        val sessions = listOf(session(LocalDate.of(2026, 12, 31)), session(LocalDate.of(2027, 1, 2)))
        val weeks = grouped(sessions, range, Bucket.WEEK, 1)
        assertEquals(LocalDate.of(2026, 12, 14), weeks.first().first)
        assertEquals(listOf(0, 0, 2, 0), weeks.map { it.second.workouts })
        val months = grouped(sessions, range, Bucket.MONTH, 1)
        assertEquals(listOf(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1)), months.map { it.first })
        assertEquals(listOf(1, 1), months.map { it.second.workouts })
    }

    @Test
    fun bucketDependsOnLength() {
        assertEquals(Bucket.WEEK, bucketFor(Period.QUARTER.range(day)!!))
        assertEquals(Bucket.MONTH, bucketFor(Period.YEAR.range(day)!!))
        assertEquals(Bucket.WEEK, bucketFor(DateRange(day, day)))
    }

    @Test
    fun monthGridFillsWholeWeeks() {
        val monday = monthGrid(YearMonth.of(2026, 12), 1)
        assertEquals(35, monday.size)
        assertEquals(LocalDate.of(2026, 12, 1), monday[1])
        val sunday = monthGrid(YearMonth.of(2026, 2), 7)
        assertEquals(28, sunday.size)
        assertEquals(LocalDate.of(2026, 2, 1), sunday.first())
    }

    @Test
    fun suggestsNextDayInCycle() {
        val plans = listOf(PlanRef(1, listOf(10, 11)), PlanRef(2, listOf(20, 21, 22)))
        assertEquals(22L, suggestedDay(plans, listOf(DoneRef(2, 21), DoneRef(1, 10))))
        assertEquals(20L, suggestedDay(plans, listOf(DoneRef(2, 22))))
        assertEquals(11L, suggestedDay(plans, listOf(DoneRef(null, null), DoneRef(2, null), DoneRef(1, 10))))
        assertEquals(10L, suggestedDay(plans, emptyList()))
        assertEquals(5L, suggestedDay(listOf(PlanRef(3, listOf(5))), listOf(DoneRef(3, 5))))
        assertNull(suggestedDay(listOf(PlanRef(1, emptyList())), emptyList()))
        assertNull(suggestedDay(emptyList(), listOf(DoneRef(1, 10))))
    }

    @Test
    fun bestWeightPerReps() {
        val sets = listOf(TestSet(100.0, 1.0), TestSet(80.0, 8.0), TestSet(80.0, 9.0), TestSet(60.0, 12.0))
        assertEquals(sets[0], bestForReps(sets, 1))
        assertEquals(sets[1], bestForReps(sets, 3))
        assertEquals(sets[3], bestForReps(sets, 10))
        assertNull(bestForReps(sets, 15))
    }

    @Test
    fun sessionMetricsWithSinglePoint() {
        val sets = listOf(TestSet(60.0, 10.0))
        assertEquals(80.0, Metric.ONE_REP_MAX.ofSession(sets)!!, 1e-9)
        assertEquals(600.0, Metric.VOLUME.ofSession(sets)!!, 1e-9)
        assertEquals(1200.0, Metric.VOLUME.ofSession(sets + sets)!!, 1e-9)
        assertNull(Metric.TIME.ofSession(sets))
        assertEquals(90.0, Metric.TIME.ofSession(listOf(TestSet(timeSec = 90)))!!, 1e-9)
    }

    @Test
    fun plannedSetsAndMissingGroups() {
        val sets = plannedSets(
            listOf(Planned("4x8", Muscle.CHEST, listOf(Muscle.SHOULDERS)), Planned("al fallo", Muscle.LATS, emptyList()))
        )
        assertEquals(4.0, sets[Muscle.CHEST]!!, 1e-9)
        assertEquals(2.0, sets[Muscle.SHOULDERS]!!, 1e-9)
        assertEquals(3.0, sets[Muscle.LATS]!!, 1e-9)
        assertEquals(listOf(Muscle.QUADRICEPS, Muscle.HAMSTRINGS, Muscle.GLUTES), missingGroups(sets))
    }

    @Test
    fun searchIgnoresCaseAndAccents() {
        assertTrue(matches("biceps", listOf("Curl de Bíceps")))
        assertTrue(matches("  ", emptyList()))
        assertFalse(matches("remo", listOf("Sentadilla")))
    }
}
