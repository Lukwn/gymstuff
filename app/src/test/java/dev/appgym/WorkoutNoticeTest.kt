package dev.appgym

import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Effort
import dev.appgym.domain.Muscle
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.timer.Notice
import dev.appgym.timer.Phase
import dev.appgym.timer.Rest
import dev.appgym.timer.noticeOf
import dev.appgym.timer.placeOf
import dev.appgym.timer.restChip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutNoticeTest {
    private val workout = Workout(id = 1, name = "Torso", status = WorkoutStatus.ACTIVE, startedAt = 1000)

    private fun set(i: Int, reps: Int = 10, effort: Int? = null, group: Int? = null) = WorkoutSet(
        id = i + 1L, workoutExerciseId = 1, weightKg = 40.0, reps = reps.toDouble(), effort = effort,
        completedAt = i.toLong(), setGroup = group,
    )

    private fun sets(n: Int) = List(n) { set(it) }

    private fun exercise(
        id: Long,
        name: String = "Ejercicio $id",
        sets: List<WorkoutSet> = emptyList(),
        target: String = "3x8-12",
        finished: Boolean = false,
    ) = WorkoutExerciseFull(
        WorkoutExercise(id = id, workoutId = 1, exerciseId = id, target = target, finishedAt = if (finished) 1 else null),
        Exercise(id = id, name = name, muscle = Muscle.LATS),
        sets,
    )

    private fun notice(
        exercises: List<WorkoutExerciseFull>,
        last: List<WorkoutSet> = emptyList(),
        restEndsAt: Long? = null,
        now: Long = 2000,
    ) = noticeOf(
        workout, exercises.isNotEmpty(), placeOf(exercises, 0), last,
        restEndsAt?.let { Rest(0, it, "") }, now, WeightUnit.KG,
    )

    @Test
    fun `without a viewed exercise the first pending one is current`() {
        val list = listOf(exercise(1, finished = true), exercise(2, sets = sets(3)), exercise(3), exercise(4))
        val place = placeOf(list, 0)!!
        assertEquals(3L, place.current.entry.id)
        assertEquals(4L, place.next?.entry?.id)
    }

    @Test
    fun `an unfinished viewed exercise wins even out of order`() {
        val list = listOf(exercise(1), exercise(2), exercise(3, sets = sets(3)))
        val place = placeOf(list, 3)!!
        assertEquals(3L, place.current.entry.id)
        assertEquals(true, place.complete)
        assertEquals(1L, place.next?.entry?.id)
    }

    @Test
    fun `a finished viewed exercise moves on, wrapping to the start`() {
        val list = listOf(exercise(1), exercise(2, finished = true), exercise(3))
        assertEquals(3L, placeOf(list, 2)?.current?.entry?.id)
        val last = listOf(exercise(1), exercise(2), exercise(3, finished = true))
        assertEquals(1L, placeOf(last, 3)?.current?.entry?.id)
    }

    @Test
    fun `nothing pending means no place`() {
        val list = listOf(exercise(1, finished = true), exercise(2, sets = sets(3)))
        assertNull(placeOf(list, 0))
        assertNull(placeOf(list, 1))
        assertEquals(
            Notice("Torso", "Todos los ejercicios hechos", "", 1000, Phase.TRAINING),
            notice(list),
        )
    }

    @Test
    fun `warmups do not count and a group counts once`() {
        val sets = listOf(set(0, effort = Effort.WARMUP.value), set(1, group = 1), set(2, group = 1))
        assertEquals(2, placeOf(listOf(exercise(1, sets = sets)), 0)?.set)
    }

    @Test
    fun `training shows the same series of last time`() {
        val last = listOf(set(0, effort = Effort.WARMUP.value), set(1, reps = 12), set(2, reps = 9))
        val notice = notice(listOf(exercise(1, "Remo", sets = listOf(set(0, reps = 11)))), last)
        assertEquals("Remo", notice.title)
        assertEquals("Serie 2 de 3 · 40 kg × 9", notice.text)
        assertEquals("Serie 2", notice.chip)
        assertEquals("Torso", notice.workout)
        assertEquals(1000L, notice.clockAt)
        assertEquals(0L, notice.restMs)
    }

    @Test
    fun `training without that series last time says only the series`() {
        val notice = notice(listOf(exercise(1, "Remo", sets = sets(1), target = "")), sets(1))
        assertEquals("Serie 2", notice.text)
    }

    @Test
    fun `a complete exercise points to the next one`() {
        val list = listOf(exercise(1, "Remo", sets = sets(3)), exercise(2, "Press"))
        fun at(restEndsAt: Long?) =
            noticeOf(workout, true, placeOf(list, 1), sets(3), restEndsAt?.let { Rest(0, it, "") }, 2000, WeightUnit.KG)
        assertEquals("Series completas · sigue Press", at(null).text)
        assertNull(at(null).chip)
        assertEquals("Sigue Press · Series completas · Remo", at(5000).text)
    }

    @Test
    fun `the second arm is still the same series`() {
        val last = listOf(set(0, group = 1), set(1, reps = 9, group = 1), set(2, group = 2), set(3, reps = 8, group = 2))
        fun text(vararg today: WorkoutSet) = notice(listOf(exercise(1, "Curl", sets = today.toList(), target = "2x10")), last).text
        val first = arrayOf(set(0, group = 5), set(1, group = 5))
        assertEquals("Serie 1 de 2 · 40 kg × 10 + 40 kg × 9", text(set(0)))
        assertEquals("Serie 2 de 2 · 40 kg × 10 + 40 kg × 8", text(*first))
    }

    @Test
    fun `a marked exercise keeps the series number without a reference`() {
        fun text(vararg today: WorkoutSet): String {
            val row = exercise(1, "Curl", sets = today.toList())
            return notice(listOf(row.copy(exercise = row.exercise.copy(unilateral = true)))).text
        }
        assertEquals("Serie 1 de 3", text(set(0)))
        assertEquals("Serie 2 de 3", text(set(0, group = 1), set(1, group = 1)))
        assertEquals("Serie 1 de 3", text(set(0, effort = Effort.WARMUP.value)))
    }

    @Test
    fun `an exercise is not complete until its last arm`() {
        val last = listOf(set(0, group = 1), set(1, group = 1))
        fun text(vararg today: WorkoutSet) = noticeOf(
            workout, true, placeOf(listOf(exercise(1, "Curl", sets = today.toList(), target = "1x10"), exercise(2, "Press")), 1),
            last, null, 2000, WeightUnit.KG,
        ).text
        assertEquals("Serie 1 de 1 · 40 kg × 10 + 40 kg × 10", text(set(0)))
        assertEquals("Series completas · sigue Press", text(set(0, group = 1), set(1, group = 1)))
    }

    @Test
    fun `resting says what comes next`() {
        val notice = notice(listOf(exercise(1, "Remo", sets = sets(2))), sets(3), restEndsAt = 5000)
        assertEquals("Descansando", notice.title)
        assertEquals("Toca 40 kg × 10 · Serie 3 de 3 · Remo", notice.text)
        assertNull(notice.chip)
        assertEquals(5000L, notice.clockAt)
        assertEquals(5000L, notice.restMs)
    }

    @Test
    fun `resting without a reference says only where you are`() {
        val notice = notice(listOf(exercise(1, "Remo", sets = sets(2))), restEndsAt = 5000)
        assertEquals("Serie 3 de 3 · Remo", notice.text)
    }

    @Test
    fun `resting without exercises names the workout`() {
        assertEquals(
            Notice("Descansando", "Torso", "", 5000, Phase.RESTING, restMs = 5000),
            notice(emptyList(), restEndsAt = 5000),
        )
    }

    @Test
    fun `after the rest it says you are over and keeps the text`() {
        val list = listOf(exercise(1, "Remo", sets = sets(2)))
        val resting = notice(list, restEndsAt = 5000)
        assertEquals(
            resting.copy(title = "Te has pasado del descanso", phase = Phase.RESTED, chip = "Pasado"),
            notice(list, restEndsAt = 5000, now = 9000),
        )
    }

    @Test
    fun `the art carries the heaviest weight of the reference series`() {
        val list = listOf(exercise(1, "Remo", sets = sets(1)))
        val last = listOf(set(0), set(1, group = 1).copy(weightKg = 50.0), set(2, group = 1).copy(weightKg = 45.0))
        assertEquals(50.0, notice(list, last).art?.weightKg)
        assertEquals(1L, notice(list, last).art?.entryId)
        // Sin esa serie en la referencia, el de la última de hoy.
        assertEquals(40.0, notice(list).art?.weightKg)
        assertNull(notice(listOf(exercise(1))).art?.weightKg)
        assertNull(notice(emptyList()).art)
    }

    @Test
    fun `the chip rounds the time left up and never goes negative`() {
        assertEquals("1:23", restChip(82_001, 0))
        assertEquals("0:05", restChip(5000, 0))
        assertEquals("0:01", restChip(5000, 4999))
        assertEquals("0:00", restChip(5000, 9000))
    }

    @Test
    fun `the last half second of the rest already counts as rested`() {
        assertEquals(Phase.RESTING, notice(emptyList(), restEndsAt = 5000, now = 4499).phase)
        assertEquals(Phase.RESTED, notice(emptyList(), restEndsAt = 5000, now = 4600).phase)
    }

    @Test
    fun `a workout without exercises asks for the first one`() {
        assertEquals(
            Notice("Torso", "Añade el primer ejercicio", "", 1000, Phase.TRAINING),
            notice(emptyList()),
        )
    }
}
