package dev.appgym

import dev.appgym.domain.CopyRef
import dev.appgym.domain.expiredCopies
import dev.appgym.domain.shouldWarnDrive
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveCopiesTest {
    private fun copy(id: String, date: String, zone: ZoneId = ZoneOffset.UTC) =
        CopyRef(id, LocalDateTime.parse(date).atZone(zone).toInstant().toEpochMilli())

    @Test
    fun `keeps the ten newest and the last of each month`() {
        val old = listOf(copy("ene-1", "2026-01-05T10:00"), copy("ene-2", "2026-01-20T10:00"), copy("feb", "2026-02-10T10:00"))
        val march = (1..12).map { copy("mar-$it", "2026-03-%02dT10:00".format(it)) }
        val expired = expiredCopies((old + march).shuffled(), ZoneOffset.UTC)
        assertEquals(listOf("mar-2", "mar-1", "ene-1"), expired.map { it.id })
    }

    @Test
    fun `nothing expires with few copies`() {
        assertEquals(emptyList<CopyRef>(), expiredCopies(emptyList(), ZoneOffset.UTC))
        assertEquals(emptyList<CopyRef>(), expiredCopies((1..10).map { copy("$it", "2026-03-%02dT10:00".format(it)) }, ZoneOffset.UTC))
    }

    @Test
    fun `months follow the local zone`() {
        val zone = ZoneId.of("Europe/Madrid")
        // En UTC las dos son de marzo; en Madrid, la segunda ya es de abril.
        val copies = listOf(copy("marzo", "2026-03-31T12:00", ZoneOffset.UTC), copy("abril", "2026-03-31T23:30", ZoneOffset.UTC))
        assertEquals(emptyList<CopyRef>(), expiredCopies(copies, zone, keep = 1))
        assertEquals(listOf("marzo"), expiredCopies(copies, ZoneOffset.UTC, keep = 1).map { it.id })
    }

    @Test
    fun `warns after more than three workouts`() {
        assertFalse(shouldWarnDrive(3))
        assertTrue(shouldWarnDrive(4))
    }
}
