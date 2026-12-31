package dev.appgym

import dev.appgym.data.db.WorkoutSet
import dev.appgym.data.repo.joinWithPrevious
import dev.appgym.data.repo.splitGroup
import dev.appgym.data.repo.withSet
import dev.appgym.domain.Effort
import dev.appgym.domain.matchSets
import dev.appgym.domain.otherSideNext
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

    /** Guarda como la pantalla del entreno: junta si toca el otro lado y es de la misma clase. */
    private fun save(sets: List<WorkoutSet>, warmup: Boolean = false): List<WorkoutSet> {
        val set = WorkoutSet(workoutExerciseId = 1, effort = if (warmup) Effort.WARMUP.value else null)
        val open = matchSets(sets, emptyList()).otherSideNext(sets, true)
        val grouped = open && (sets.last().effort == Effort.WARMUP.value) == warmup
        return withSet(sets, set, grouped).map { if (it.id == 0L) it.copy(id = sets.size + 1L) else it }
    }

    private fun open(sets: List<WorkoutSet>) = matchSets(sets, emptyList()).otherSideNext(sets, true)

    @Test
    fun `sides pair up without a reference`() {
        var sets = emptyList<WorkoutSet>()
        val steps = listOf(true, false, true, false).map { expected ->
            sets = save(sets)
            assertEquals(expected, open(sets))
            sets.map { it.setGroup }
        }
        assertEquals(listOf(listOf(null), listOf(1, 1), listOf(1, 1, null), listOf(1, 1, 2, 2)), steps)
    }

    @Test
    fun `a warmup is not joined with a work set`() {
        val sets = save(save(emptyList(), warmup = true))
        assertEquals(listOf<Int?>(null, null), sets.map { it.setGroup })
        assertEquals(true, open(sets))
    }

    @Test
    fun `a third set does not join two loose ones`() {
        val sets = save(sets(null, null))
        assertEquals(listOf<Int?>(null, null, null), sets.map { it.setGroup })
        assertEquals(true, open(sets))
    }

    @Test
    fun `splitting clears the whole group, found by id`() {
        val sets = sets(1, 1, 2, 2, null)
        assertEquals(mapOf(1L to null, 2L to null), changes(splitGroup(sets, sets[1].copy(reps = 5.0, setGroup = null))))
        assertEquals(emptyList<WorkoutSet>(), splitGroup(sets, sets[4]))
    }
}
