package dev.appgym

import dev.appgym.data.db.PastSession
import dev.appgym.data.db.SetRow
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutSet
import dev.appgym.data.repo.automaticReference
import dev.appgym.data.repo.bestSession
import dev.appgym.domain.Advice
import dev.appgym.domain.Effort
import dev.appgym.domain.Muscle
import dev.appgym.domain.Suggestion
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.ui.workout.sessionsFrom
import dev.appgym.ui.workout.suggestionText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun workout(name: String, dayId: Long? = null) =
    Workout(id = 100, dayId = dayId, name = name, status = WorkoutStatus.ACTIVE, startedAt = 100)

/** [id] mayor = más reciente. */
private fun past(id: Long, name: String, dayId: Long? = null) = PastSession(id, id, dayId, name, id)

private fun set(weight: Double? = null, reps: Int? = null, time: Int? = null, effort: Int? = null) =
    WorkoutSet(workoutExerciseId = 1, weightKg = weight, reps = reps?.toDouble(), timeSec = time, effort = effort)

private fun row(entryId: Long) =
    SetRow(entryId, entryId, entryId, 1, entryId, Muscle.entries.first(), emptyList(), 50.0, 8.0, null, null, null, null)

private fun suggestion(kg: Double?, reps: Int, last: Int) = Suggestion(1, kg, reps, Advice.MORE_REPS, last, 10, 2.5, 0)

class ReferenceTest {
    @Test
    fun `prefers the last session of the same routine day`() {
        val sessions = listOf(past(3, "Pierna", dayId = 2), past(2, "Otro nombre", dayId = 1), past(1, "Torso", dayId = 1))
        assertEquals(2L, automaticReference(sessions, workout("Torso A", dayId = 1))?.entryId)
    }

    @Test
    fun `matches by name without a day`() {
        val sessions = listOf(past(2, "Pierna"), past(1, " torso "))
        assertEquals(1L, automaticReference(sessions, workout("Torso"))?.entryId)
    }

    @Test
    fun `falls back to the most recent one`() {
        val sessions = listOf(past(2, "Pierna"), past(1, "Espalda"))
        assertEquals(2L, automaticReference(sessions, workout("Torso", dayId = 7))?.entryId)
        assertNull(automaticReference(emptyList(), workout("Torso")))
    }

    @Test
    fun `generic names do not match`() {
        listOf("Entreno libre", "Entreno").forEach { name ->
            val sessions = listOf(past(2, "Pierna"), past(1, name))
            assertEquals(name, 2L, automaticReference(sessions, workout(name))?.entryId)
        }
    }

    @Test
    fun `best session by estimated max, ignoring warmups`() {
        val recent = listOf(set(60.0, 8), set(100.0, 5, effort = Effort.WARMUP.value))
        val older = listOf(set(70.0, 8))
        assertEquals(older, bestSession(listOf(recent, older)))
    }

    @Test
    fun `best session by reps or time without weight`() {
        val few = listOf(set(reps = 8))
        val many = listOf(set(reps = 12))
        assertEquals(many, bestSession(listOf(few, many)))
        val short = listOf(set(time = 30))
        val long = listOf(set(time = 60))
        assertEquals(long, bestSession(listOf(short, long)))
        assertNull(bestSession(listOf(listOf(set()))))
    }

    @Test
    fun `a tie goes to the most recent session`() {
        val recent = listOf(set(60.0, 8))
        val older = listOf(set(60.0, 8))
        assertEquals(true, bestSession(listOf(recent, older)) === recent)
    }

    @Test
    fun `sessions from the reference leave out the later ones`() {
        val sessions = listOf(listOf(row(3)), listOf(row(2)), listOf(row(1)))
        assertEquals(sessions.drop(1), sessionsFrom(sessions, 2))
        assertEquals(emptyList<List<SetRow>>(), sessionsFrom(sessions, null))
        assertEquals(emptyList<List<SetRow>>(), sessionsFrom(sessions, 9))
    }

    @Test
    fun `short suggestion text`() {
        assertEquals("prueba 8", suggestionText(suggestion(100.0, 8, last = 7), set(100.0, 7), WeightUnit.KG))
        assertEquals("repite 7", suggestionText(suggestion(100.0, 7, last = 7), set(100.0, 7), WeightUnit.KG))
        assertEquals("prueba 102,5 kg × 8", suggestionText(suggestion(102.5, 8, last = 10), set(100.0, 10), WeightUnit.KG))
    }
}
