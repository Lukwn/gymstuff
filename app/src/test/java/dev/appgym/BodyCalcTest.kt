package dev.appgym

import dev.appgym.domain.BodyCalc
import dev.appgym.domain.GoalStatus
import dev.appgym.domain.IntervalConfig
import dev.appgym.domain.MeasureType
import dev.appgym.domain.PhaseKind
import dev.appgym.domain.Sex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyCalcTest {
    private val kgPlates = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    @Test
    fun percentTable() {
        val rows = BodyCalc.percentTable(100.0)!!
        assertEquals(11, rows.size)
        assertEquals(100.0, rows.first().weight, 1e-9)
        assertEquals(50, rows.last().percent)
        assertEquals(50.0, rows.last().weight, 1e-9)
        assertNull(BodyCalc.percentTable(null))
        assertNull(BodyCalc.percentTable(0.0))
    }

    @Test
    fun platesExact() {
        val load = BodyCalc.plates(100.0, 20.0, kgPlates)!!
        assertEquals(listOf(25.0, 15.0), load.perSide)
        assertEquals(100.0, load.total, 1e-9)
        assertTrue(load.exact)
    }

    @Test
    fun platesBarOnly() {
        val load = BodyCalc.plates(20.0, 20.0, kgPlates)!!
        assertTrue(load.perSide.isEmpty())
        assertTrue(load.exact)
    }

    @Test
    fun platesNotPossible() {
        val load = BodyCalc.plates(101.0, 20.0, kgPlates)!!
        assertFalse(load.exact)
        assertEquals(100.0, load.total, 1e-9)
        assertEquals(1.0, load.missing, 1e-9)
    }

    @Test
    fun platesWhereGreedyWouldFail() {
        val load = BodyCalc.plates(100.0, 20.0, listOf(25.0, 20.0))!!
        assertEquals(listOf(20.0, 20.0), load.perSide)
        assertTrue(load.exact)
    }

    @Test
    fun platesImpossibleInput() {
        assertNull(BodyCalc.plates(null, 20.0, kgPlates))
        assertNull(BodyCalc.plates(15.0, 20.0, kgPlates))
        assertNull(BodyCalc.plates(0.0, 0.0, kgPlates))
        assertEquals(20.0, BodyCalc.plates(60.0, 20.0, emptyList())!!.total, 1e-9)
    }

    @Test
    fun platesOneSide() {
        val load = BodyCalc.plates(70.0, 0.0, kgPlates, sides = 1)!!
        assertEquals(listOf(25.0, 25.0, 20.0), load.perSide)
        assertEquals(70.0, load.total, 1e-9)
    }

    @Test
    fun bmi() {
        assertEquals(24.69, BodyCalc.bmi(80.0, 180.0)!!, 0.01)
        assertEquals("Peso normal", BodyCalc.bmiCategory(24.69))
        assertEquals("Sobrepeso", BodyCalc.bmiCategory(25.0))
        assertNull(BodyCalc.bmi(null, 180.0))
        assertNull(BodyCalc.bmi(80.0, 0.0))
    }

    @Test
    fun bmr() {
        assertEquals(1780.0, BodyCalc.bmr(Sex.MALE, 80.0, 180.0, 30)!!, 1e-9)
        assertEquals(1614.0, BodyCalc.bmr(Sex.FEMALE, 80.0, 180.0, 30)!!, 1e-9)
        assertNull(BodyCalc.bmr(Sex.MALE, 80.0, 180.0, 0))
        assertNull(BodyCalc.bmr(Sex.MALE, 0.0, 180.0, 30))
    }

    @Test
    fun bodyFat() {
        assertEquals(16.1, BodyCalc.bodyFat(Sex.MALE, 180.0, 38.0, 85.0, null)!!, 0.1)
        assertEquals(26.4, BodyCalc.bodyFat(Sex.FEMALE, 165.0, 32.0, 72.0, 96.0)!!, 0.1)
        assertNull(BodyCalc.bodyFat(Sex.MALE, 180.0, 40.0, 40.0, null))
        assertNull(BodyCalc.bodyFat(Sex.FEMALE, 165.0, 32.0, 72.0, null))
        assertNull(BodyCalc.bodyFat(Sex.MALE, null, 38.0, 85.0, null))
    }

    @Test
    fun heartRate() {
        assertEquals(187, BodyCalc.maxHeartRate(30))
        val zones = BodyCalc.heartZones(30)!!
        assertEquals(5, zones.size)
        assertEquals(94, zones.first().from)
        assertEquals(187, zones.last().to)
        assertNull(BodyCalc.maxHeartRate(0))
        assertNull(BodyCalc.heartZones(null))
    }

    @Test
    fun calories() {
        assertEquals(400.0, BodyCalc.calories(10.0, 80.0, 30.0)!!, 1e-9)
        assertNull(BodyCalc.calories(10.0, 80.0, 0.0))
        assertNull(BodyCalc.calories(10.0, null, 30.0))
    }

    @Test
    fun proportions() {
        val ideal = BodyCalc.proportions(17.0)!!
        assertEquals(110.5, ideal.getValue(MeasureType.CHEST), 1e-9)
        assertEquals(77.35, ideal.getValue(MeasureType.WAIST), 1e-9)
        assertNull(BodyCalc.proportions(null))
        assertNull(BodyCalc.proportions(0.0))
    }

    @Test
    fun goalsUpAndDown() {
        assertEquals(0.5f, BodyCalc.goalProgress(100.0, 110.0, 120.0), 1e-6f)
        assertEquals(0.5f, BodyCalc.goalProgress(90.0, 85.0, 80.0), 1e-6f)
        assertEquals(0f, BodyCalc.goalProgress(90.0, 95.0, 80.0), 1e-6f)
        assertEquals(1f, BodyCalc.goalProgress(90.0, 79.0, 80.0), 1e-6f)
        assertEquals(GoalStatus.REACHED, BodyCalc.goalStatus(90.0, 80.0, 80.0, expired = true))
        assertEquals(GoalStatus.EXPIRED, BodyCalc.goalStatus(90.0, 85.0, 80.0, expired = true))
        assertEquals(GoalStatus.ACTIVE, BodyCalc.goalStatus(100.0, 110.0, 120.0, expired = false))
    }

    @Test
    fun intervalPhases() {
        val phases = IntervalConfig(prepare = 10, work = 20, rest = 10, rounds = 8).phases()
        assertEquals(16, phases.size)
        assertEquals(PhaseKind.PREPARE, phases.first().kind)
        assertEquals(PhaseKind.WORK, phases.last().kind)
        assertEquals(8, phases.last().round)
        assertEquals(240, IntervalConfig().totalSeconds)
        assertTrue(IntervalConfig(rounds = 0).phases().isEmpty())
    }
}
