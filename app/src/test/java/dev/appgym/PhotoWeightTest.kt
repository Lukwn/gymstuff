package dev.appgym

import dev.appgym.domain.closestByDate
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoWeightTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.of(2026, 1, 10)

    private fun at(hour: Int, day: LocalDate = today) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun closest(photo: Long, vararg weighIns: Long) = closestByDate(weighIns.toList(), photo, zone) { it }

    @Test
    fun `no weigh-ins, no weight`() = assertNull(closest(at(12)))

    @Test
    fun `same day beats one closer in hours on another day`() =
        assertEquals(at(1), closest(at(23), at(1), at(0, today.plusDays(1))))

    @Test
    fun `two on the same day, the closest in time wins`() = assertEquals(at(18), closest(at(17), at(8), at(18)))

    @Test
    fun `seven days count and eight do not`() {
        assertEquals(at(8, today.minusDays(7)), closest(at(22), at(8, today.minusDays(7))))
        assertNull(closest(at(8), at(22, today.minusDays(8))))
    }

    @Test
    fun `a weigh-in after the photo works`() = assertEquals(at(8, today.plusDays(3)), closest(at(12), at(8, today.plusDays(3))))
}
