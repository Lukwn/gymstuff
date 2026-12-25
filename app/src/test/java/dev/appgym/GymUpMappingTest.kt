package dev.appgym

import dev.appgym.domain.Equipment
import dev.appgym.domain.GoalType
import dev.appgym.domain.GymUpMapping
import dev.appgym.domain.MeasureType
import dev.appgym.domain.Muscle
import dev.appgym.domain.WorkoutStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GymUpMappingTest {
    @Test
    fun `muscle and measure tables cover every id`() {
        assertEquals(Muscle.entries.toSet(), (1..17).map { GymUpMapping.muscle(it) }.toSet())
        assertEquals(MeasureType.entries.toSet(), (1..19).map { GymUpMapping.measure(it) }.toSet())
        assertEquals(MeasureType.HIPS, GymUpMapping.measure(19))
        assertEquals(MeasureType.CHEST_FLEXED, GymUpMapping.measure(16))
        assertNull(GymUpMapping.muscle(0))
        assertNull(GymUpMapping.measure(20))
    }

    @Test
    fun `secondary muscles accept both separators`() {
        assertEquals(listOf(Muscle.ABDOMINALS, Muscle.GLUTES), GymUpMapping.muscles("9;12"))
        assertEquals(listOf(Muscle.GLUTES, Muscle.QUADRICEPS), GymUpMapping.muscles("12,14,x"))
        assertEquals(emptyList<Muscle>(), GymUpMapping.muscles(null))
    }

    @Test
    fun `codes outside the tables are tolerated`() {
        assertEquals(Equipment.OTHER, GymUpMapping.equipment(8))
        assertEquals(Equipment.OTHER, GymUpMapping.equipment(null))
        assertNull(GymUpMapping.force(4))
        assertEquals(GoalType.MEASURE, GymUpMapping.goalType(3))
        assertNull(GymUpMapping.goalType(9))
        assertNull(GymUpMapping.effort(0))
        assertEquals(5, GymUpMapping.effort(5))
    }

    @Test
    fun `weight applies the formula of the set`() {
        assertEquals(60.0, GymUpMapping.weightKg(60.0, null, null)!!, 0.0)
        assertEquals(60.0, GymUpMapping.weightKg(20.0, 2.0, 20.0)!!, 0.0)
        assertNull(GymUpMapping.weightKg(null, 2.0, 20.0))
    }

    @Test
    fun `time is stored in minutes`() {
        assertEquals(90, GymUpMapping.timeSec(1.5))
        assertEquals(20, GymUpMapping.timeSec(0.33333334))
        assertNull(GymUpMapping.timeSec(0.0))
    }

    @Test
    fun `filler rep is dropped when reps are not measured`() {
        assertNull(GymUpMapping.reps(1.0, measured = false))
        assertEquals(1.0, GymUpMapping.reps(1.0, measured = true)!!, 0.0)
        assertEquals(8.0, GymUpMapping.reps(8.0, measured = false)!!, 0.0)
    }

    @Test
    fun `imported workouts are never active`() {
        assertEquals(WorkoutStatus.DONE, GymUpMapping.status(5, 1, null, 10))
        assertEquals(WorkoutStatus.PLANNED, GymUpMapping.status(0, 20, null, 10))
        assertEquals(WorkoutStatus.PLANNED, GymUpMapping.status(0, 1, 1, 10))
        assertEquals(WorkoutStatus.DONE, GymUpMapping.status(0, 1, null, 10))
    }

    @Test
    fun `superset children stay together and headers disappear`() {
        data class Node(val id: Long, val parent: Long?, val header: Boolean, val order: Long)
        val rows = listOf(
            Node(1, null, false, 1),
            Node(2, null, true, 2),
            Node(3, 2, false, 2),
            Node(4, 2, false, 1),
            Node(5, null, false, 3),
            Node(6, null, true, 4),
            Node(7, 6, false, 1),
            Node(8, 99, false, 5),
        )
        val result = GymUpMapping.flatten(rows, { it.id }, { it.parent }, { it.header }, { it.order })
            .map { (node, group) -> node.id to group }
        assertEquals(listOf(1L to null, 4L to 1, 3L to 1, 5L to null, 7L to null, 8L to null), result)
    }

    @Test
    fun `contiguous equal bind times form separate groups`() {
        val a = 100L
        val b = 200L
        assertEquals(listOf(1, 1, 2, 2, 3, 3), GymUpMapping.setGroups(listOf(a, a, b, b, a, a)))
        assertEquals(List(7) { null }, GymUpMapping.setGroups(listOf(null, null, 0L, 0L, a, b, a)))
        assertEquals(listOf(null, 1, 1, 1, null), GymUpMapping.setGroups(listOf(b, a, a, a, null)))
    }

    @Test
    fun `factory exercises without catalog entry have a name`() {
        assertEquals("Zancada estática", GymUpMapping.exerciseName(18, Muscle.QUADRICEPS))
        assertEquals("Ejercicio de pecho (999)", GymUpMapping.exerciseName(999, Muscle.CHEST))
        assertEquals("Burpees", GymUpMapping.catalogKeys[103])
    }
}
