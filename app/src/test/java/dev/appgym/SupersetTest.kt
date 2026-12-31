package dev.appgym

import dev.appgym.data.db.Exercise
import dev.appgym.data.db.PlanExercise
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.Muscle
import dev.appgym.ui.programs.linkPlans
import dev.appgym.ui.programs.nextToLink
import dev.appgym.ui.programs.planGroup
import dev.appgym.ui.programs.unlinkPlans
import dev.appgym.ui.workout.canLinkNext
import dev.appgym.ui.workout.linkNext
import dev.appgym.ui.workout.unlinkGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupersetTest {
    private fun plans(vararg groups: Int?) = groups.mapIndexed { i, group ->
        PlanExercise(id = i + 1L, dayId = 1, exerciseId = 1, position = i, superset = group)
    }

    private fun groups(plans: List<PlanExercise>) = plans.map { it.superset }

    private fun entries(vararg groups: Int?) = groups.mapIndexed { i, group ->
        WorkoutExerciseFull(
            WorkoutExercise(id = i + 1L, workoutId = 1, exerciseId = 1, position = i, superset = group),
            Exercise(id = 1, name = "Press", muscle = Muscle.entries.first(), equipment = Equipment.entries.first(), category = Category.entries.first()),
            emptyList(),
        )
    }

    private fun changes(entries: List<WorkoutExercise>) = entries.associate { it.id to it.superset }

    @Test
    fun `two loose exercises of a day get a new number`() {
        assertEquals(listOf(2, 2, null, 1, 1), groups(linkPlans(plans(null, null, null, 1, 1), 1, 2)))
    }

    @Test
    fun `a day exercise already grouped brings its group to the next one`() {
        val plans = plans(1, 1, null)
        assertEquals(3L, nextToLink(plans, 2)?.id)
        assertEquals(listOf(1, 1, 1), groups(linkPlans(plans, 2, 3)))
    }

    @Test
    fun `linking two groups of a day moves every member`() {
        assertEquals(listOf(1, 1, 1, 1), groups(linkPlans(plans(1, 1, 2, 2), 2, 3)))
    }

    @Test
    fun `no next to link at the end or inside a group`() {
        assertNull(nextToLink(plans(null, null), 2))
        assertNull(nextToLink(plans(1, 1), 1))
    }

    @Test
    fun `undoing a day superset leaves the others`() {
        val plans = plans(1, 1, 2, 2)
        assertEquals(listOf(null, null, 2, 2), groups(unlinkPlans(plans, 2)))
        assertEquals(emptyList<PlanExercise>(), planGroup(plans(1, null), 1))
    }

    @Test
    fun `two loose exercises of a workout get a new number`() {
        assertEquals(mapOf(1L to 2, 2L to 2), changes(linkNext(entries(null, null, 1, 1), 0)))
    }

    @Test
    fun `a grouped workout exercise takes the next one with it`() {
        assertEquals(mapOf(1L to 1, 2L to 1, 3L to 1), changes(linkNext(entries(1, 1, null), 1)))
    }

    @Test
    fun `linking two groups of a workout moves every member`() {
        assertEquals(mapOf(1L to 1, 2L to 1, 3L to 1, 4L to 1), changes(linkNext(entries(1, 1, 2, 2), 1)))
    }

    @Test
    fun `undoing a workout superset clears the whole group`() {
        val entries = entries(1, 1, null)
        assertTrue(canLinkNext(entries, 1))
        assertFalse(canLinkNext(entries, 0))
        assertFalse(canLinkNext(entries, 2))
        assertEquals(mapOf(1L to null, 2L to null), changes(unlinkGroup(entries, 1)))
    }
}
