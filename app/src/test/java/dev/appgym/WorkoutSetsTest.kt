package dev.appgym

import dev.appgym.data.db.WorkoutSet
import dev.appgym.data.repo.joinWithPrevious
import dev.appgym.data.repo.splitGroup
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutSetsTest {
    private fun sets(vararg groups: Int?) = groups.mapIndexed { i, group ->
        WorkoutSet(id = i + 1L, workoutExerciseId = 1, completedAt = i.toLong(), setGroup = group)
    }

    private fun changes(sets: List<WorkoutSet>) = sets.associate { it.id to it.setGroup }

    @Test
    fun `two loose sets get a new number`() {
        val sets = sets(3, 3, null, null)
        assertEquals(mapOf(3L to 4, 4L to 4), changes(joinWithPrevious(sets, sets[3])))
    }

    @Test
    fun `a loose set joins the previous group`() {
        val sets = sets(1, 1, null)
        assertEquals(mapOf(3L to 1), changes(joinWithPrevious(sets, sets[2])))
    }

    @Test
    fun `joining two groups moves every member`() {
        val sets = sets(1, 1, 2, 2)
        assertEquals(mapOf(3L to 1, 4L to 1), changes(joinWithPrevious(sets, sets[2])))
    }

    @Test
    fun `a grouped set brings its mates to a loose previous one`() {
        val sets = sets(null, 2, 2)
        assertEquals(mapOf(1L to 3, 2L to 3, 3L to 3), changes(joinWithPrevious(sets, sets[1])))
    }

    @Test
    fun `nothing to join for the first set or within a group`() {
        val sets = sets(1, 1)
        assertEquals(emptyList<WorkoutSet>(), joinWithPrevious(sets, sets[0]))
        assertEquals(emptyList<WorkoutSet>(), joinWithPrevious(sets, sets[1]))
    }

    @Test
    fun `splitting clears the whole group, found by id`() {
        val sets = sets(1, 1, 2, 2, null)
        assertEquals(mapOf(1L to null, 2L to null), changes(splitGroup(sets, sets[1].copy(reps = 5.0, setGroup = null))))
        assertEquals(emptyList<WorkoutSet>(), splitGroup(sets, sets[4]))
    }
}
