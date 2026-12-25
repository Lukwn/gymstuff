package dev.appgym

import dev.appgym.domain.GymUpCopies
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GymUpCopiesTest {
    private val zone = ZoneOffset.UTC
    private val christmas = LocalDateTime.of(2026, 12, 25, 15, 31, 25).toInstant(zone).toEpochMilli()

    @Test
    fun `fecha del nombre`() {
        assertEquals(christmas, GymUpCopies.nameDate("2026.12.25-15.31.25_workout.db", zone))
        assertEquals(christmas, GymUpCopies.nameDate("copia 2026.12.25-15.31.25.db", zone))
        assertNull(GymUpCopies.nameDate("workout.db", zone))
        assertNull(GymUpCopies.nameDate("2026.13.25-15.31.25_workout.db", zone))
        assertNull(GymUpCopies.nameDate("2026-12-25_workout.db", zone))
    }

    @Test
    fun `orden de la mas reciente a la mas antigua`() {
        val copies = listOf(
            "sin fecha a.db" to 0L,
            "2025.01.01-00.00.00.db" to christmas + 1000,
            "modificada.db" to christmas - 1000,
            "2026.12.25-15.31.25.db" to 0L,
            "sin fecha b.db" to 0L,
        )
        val sorted = GymUpCopies.newestFirst(copies, { GymUpCopies.Info(it.first, it.second) }, zone)
        assertEquals(
            listOf("2026.12.25-15.31.25.db", "modificada.db", "2025.01.01-00.00.00.db", "sin fecha b.db", "sin fecha a.db"),
            sorted.map { it.first },
        )
    }
}
