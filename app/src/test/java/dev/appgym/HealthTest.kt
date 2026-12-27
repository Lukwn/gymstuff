package dev.appgym

import dev.appgym.domain.DaySteps
import dev.appgym.domain.WeightEntry
import dev.appgym.domain.isPhoneOrigin
import dev.appgym.domain.lastWeek
import dev.appgym.domain.summarize
import dev.appgym.domain.withoutMidnightCopies
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthTest {
    private val today = LocalDate.of(2026, 1, 3)

    @Test
    fun `week always has seven days and keeps no data apart from zero`() {
        val week = lastWeek(today, mapOf(today to 1200L, today.minusDays(2) to 0L, today.minusDays(7) to 5L))
        assertEquals((6L downTo 0L).map { today.minusDays(it) }, week.map(DaySteps::date))
        assertEquals(listOf(null, null, null, null, 0L, null, 1200L), week.map(DaySteps::steps))
    }

    private val zone = ZoneId.of("Europe/Madrid")

    private fun weighIn(id: String, kg: Double, hour: Int, day: LocalDate = today, origin: String = "fit") =
        WeightEntry(id, kg, day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(), origin, origin)

    private fun kept(vararg entries: WeightEntry) = withoutMidnightCopies(entries.toList(), zone).map { it.id }

    @Test
    fun `midnight copy of a weigh-in is dropped`() {
        assertEquals(listOf("real"), kept(weighIn("real", 70.0, 8), weighIn("copy", 70.005, 0)))
    }

    @Test
    fun `midnight record without a twin stays`() {
        val yesterday = today.minusDays(1)
        assertEquals(listOf("alone"), kept(weighIn("alone", 70.0, 0)))
        assertEquals(listOf("a", "b"), kept(weighIn("a", 70.0, 8), weighIn("b", 70.02, 0)))
        assertEquals(listOf("a", "b"), kept(weighIn("a", 70.0, 8, yesterday), weighIn("b", 70.0, 0)))
        assertEquals(listOf("a", "b"), kept(weighIn("a", 70.0, 8), weighIn("b", 70.0, 0, origin = "scale")))
        assertEquals(listOf("a", "b"), kept(weighIn("a", 70.0, 0), weighIn("b", 70.0, 0)))
    }

    @Test
    fun `midnight is the local one of the given zone`() {
        val entries = listOf(weighIn("real", 70.0, 8), weighIn("copy", 70.0, 0))
        assertEquals(2, withoutMidnightCopies(entries, ZoneId.of("UTC")).size)
    }

    @Test
    fun `average skips today and days without data`() {
        val week = lastWeek(today, mapOf(today to 9000L, today.minusDays(1) to 1000L, today.minusDays(3) to 2001L))
        val summary = summarize(week, today)
        assertEquals(1501L, summary.average)
        assertEquals(today, summary.best?.date)
        assertEquals(12001L, summary.total)
    }

    @Test
    fun `no average without complete days`() {
        assertNull(summarize(lastWeek(today, mapOf(today to 10L)), today).average)
        assertNull(summarize(lastWeek(today, emptyMap()), today).best)
    }

    @Test
    fun `phone origin is recognised whatever its suffix`() {
        assertTrue(isPhoneOrigin("android"))
        assertTrue(isPhoneOrigin("com.android.healthconnect.phone.abc123"))
        assertFalse(isPhoneOrigin("com.google.android.apps.fitness"))
        assertFalse(isPhoneOrigin("com.android.healthconnect.controller"))
    }
}
