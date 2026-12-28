package dev.appgym

import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Effort
import dev.appgym.domain.Records
import dev.appgym.domain.WeightUnit
import dev.appgym.ui.workout.beatenRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordTest {
    private fun set(kg: Double? = null, reps: Double? = null, sec: Int? = null, effort: Int? = null) =
        WorkoutSet(workoutExerciseId = 1, weightKg = kg, reps = reps, timeSec = sec, effort = effort)

    private fun beaten(now: WorkoutSet, vararg before: WorkoutSet) =
        beatenRecord("Prensa", now, Records.of(before.toList()), WeightUnit.KG)

    @Test
    fun `el peso va por delante y no se redondea`() {
        val record = beaten(set(111.25, 11.0), set(75.0, 11.0))!!
        assertEquals(75.0, record.from, 0.0)
        assertEquals(111.25, record.to, 0.0)
        assertEquals("kg × 11", record.unit)
    }

    @Test
    fun `a igual peso cuenta el 1RM`() = assertEquals("kg de 1RM", beaten(set(80.0, 10.0), set(80.0, 8.0))!!.unit)

    @Test
    fun `sin peso cuentan las repeticiones y el tiempo`() {
        assertEquals("reps", beaten(set(reps = 12.0), set(reps = 10.0))!!.unit)
        val plank = beaten(set(sec = 95), set(sec = 80))!!
        assertEquals(95.0, plank.to, 0.0)
        assertEquals("s", plank.unit)
        assertEquals("min", beaten(set(sec = 1200), set(sec = 900))!!.unit)
    }

    @Test
    fun `no hay marca sin superar otra, ni en el calentamiento`() {
        assertNull(beaten(set(80.0, 8.0), set(80.0, 8.0)))
        assertNull(beaten(set(80.0, 8.0)))
        assertNull(beaten(set(100.0, 8.0, effort = Effort.WARMUP.value), set(80.0, 8.0)))
    }
}
