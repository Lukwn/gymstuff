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
            Notice("Torso", "Todos los ejercicios hechos", "Todos los ejercicios hechos", "", 1000, Phase.TRAINING),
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
        val list = listOf(exercise(1, "Remo", sets = listOf(set(0, reps = 11))))
        assertEquals(
            Notice(
                "Remo",
                "Serie 2 de 3 · última vez 40 kg × 9",
                "Serie 2 de 3 · objetivo 3x8-12\nÚltima vez: 40 kg × 12, 40 kg × 9\nHoy: 40 kg × 11",
                "Torso", 1000, Phase.TRAINING,
            ),
            notice(list, last),
        )
    }

    @Test
    fun `training without that series last time says only the series`() {
        val list = listOf(exercise(1, "Remo", sets = sets(1), target = ""))
        assertEquals(
            Notice("Remo", "Serie 2", "Serie 2\nÚltima vez: 40 kg × 10\nHoy: 40 kg × 10", "Torso", 1000, Phase.TRAINING),
            notice(list, sets(1)),
        )
    }

    @Test
    fun `a complete exercise points to the next one`() {
        val list = listOf(exercise(1, "Remo", sets = sets(3)), exercise(2, "Press"))
        val notice = noticeOf(workout, true, placeOf(list, 1), emptyList(), null, 2000, WeightUnit.KG)
        assertEquals("Series completas · sigue Press", notice.text)
        assertEquals(
            "Series completas · sigue Press · objetivo 3x8-12\nHoy: 40 kg × 10, 40 kg × 10, 40 kg × 10",
            notice.details,
        )
    }

    @Test
    fun `the second arm is still the same series`() {
        val last = listOf(set(0, group = 1), set(1, reps = 9, group = 1), set(2, group = 2), set(3, reps = 8, group = 2))
        fun text(vararg today: WorkoutSet) = notice(listOf(exercise(1, "Curl", sets = today.toList(), target = "2x10")), last).text
        val first = arrayOf(set(0, group = 5), set(1, group = 5))
        assertEquals("Serie 1 de 2 · última vez 40 kg × 10 + 40 kg × 9", text(set(0)))
        assertEquals("Serie 2 de 2 · última vez 40 kg × 10 + 40 kg × 8", text(*first))
    }

    @Test
    fun `an exercise is not complete until its last arm`() {
        val last = listOf(set(0, group = 1), set(1, group = 1))
        fun text(vararg today: WorkoutSet) = noticeOf(
            workout, true, placeOf(listOf(exercise(1, "Curl", sets = today.toList(), target = "1x10"), exercise(2, "Press")), 1),
            last, null, 2000, WeightUnit.KG,
        ).text
        assertEquals("Serie 1 de 1 · última vez 40 kg × 10 + 40 kg × 10", text(set(0)))
        assertEquals("Series completas · sigue Press", text(set(0, group = 1), set(1, group = 1)))
    }

    @Test
    fun `resting counts down to the end of the rest`() {
        val list = listOf(exercise(1, "Remo", sets = sets(2)))
        assertEquals(
            Notice(
                "Descanso",
                "Remo · serie 3 de 3",
                "Remo · serie 3 de 3\nHoy: 40 kg × 10, 40 kg × 10",
                "Torso", 5000, Phase.RESTING,
            ),
            notice(list, restEndsAt = 5000),
        )
        assertEquals(Notice("Descanso", "Torso", "Torso", "", 5000, Phase.RESTING), notice(emptyList(), restEndsAt = 5000))
    }

    @Test
    fun `after the rest it says so and keeps the same text`() {
        val list = listOf(exercise(1, "Remo", sets = sets(2)))
        val resting = notice(list, restEndsAt = 5000)
        assertEquals(
            resting.copy(title = "Descanso terminado", phase = Phase.RESTED),
            notice(list, restEndsAt = 5000, now = 9000),
        )
    }

    @Test
    fun `the last half second of the rest already counts as rested`() {
        assertEquals(Phase.RESTING, notice(emptyList(), restEndsAt = 5000, now = 4499).phase)
        assertEquals(Phase.RESTED, notice(emptyList(), restEndsAt = 5000, now = 4600).phase)
    }

    @Test
    fun `a workout without exercises asks for the first one`() {
        assertEquals(
            Notice("Torso", "Añade el primer ejercicio", "Añade el primer ejercicio", "", 1000, Phase.TRAINING),
            notice(emptyList()),
        )
    }
}
