package dev.appgym

import dev.appgym.domain.DaySteps
import dev.appgym.domain.SavedWeight
import dev.appgym.domain.WeightEntry
import dev.appgym.domain.dismissalOf
import dev.appgym.domain.healthKey
import dev.appgym.domain.isPhoneOrigin
import dev.appgym.domain.lastWeek
import dev.appgym.domain.newWeights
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

    private fun fresh(
        vararg entries: WeightEntry, saved: List<SavedWeight> = emptyList(), dismissed: Set<String> = emptySet(),
    ) = newWeights(entries.toList(), saved, dismissed, zone).map { it.id }

    private fun saved(e: WeightEntry, key: String? = null) = SavedWeight(e.kg, e.time, key)

    @Test
    fun `a new weigh-in is saved and a known key is not`() {
        val entry = weighIn("a", 70.0, 8)
        assertEquals(listOf("a"), fresh(entry))
        assertEquals("health:fit:${entry.time}", healthKey(entry))
        // Aunque después se haya cambiado la cifra en Medidas.
        assertEquals(emptyList<String>(), fresh(entry, saved = listOf(SavedWeight(75.0, entry.time, healthKey(entry)))))
    }

    @Test
    fun `the same day and weight already there is not saved again`() {
        val manual = listOf(saved(weighIn("m", 70.0, 21)))
        assertEquals(emptyList<String>(), fresh(weighIn("a", 70.05, 8), saved = manual))
        assertEquals(listOf("a"), fresh(weighIn("a", 70.06, 8), saved = manual))
        assertEquals(listOf("b"), fresh(weighIn("b", 70.0, 8, today.minusDays(1)), saved = manual))
    }

    @Test
    fun `deleted weigh-ins do not come back`() {
        val entry = weighIn("a", 70.02, 8)
        assertEquals(emptyList<String>(), fresh(entry, dismissed = setOf(healthKey(entry))))
        val manual = dismissalOf(saved(weighIn("m", 70.0, 21), key = "gymup:bparam:1"), zone)
        assertEquals(emptyList<String>(), fresh(entry, dismissed = manual))
        // Borrar uno descarta también su gemelo de las 00:00.
        val saved = dismissalOf(saved(weighIn("b", 70.02, 0), healthKey(weighIn("b", 70.02, 0))), zone)
        assertEquals(emptyList<String>(), fresh(entry, dismissed = saved))
    }

    @Test
    fun `different weigh-ins of a day all enter and repeated ones only once`() {
        assertEquals(listOf("a", "b"), fresh(weighIn("a", 70.0, 8), weighIn("b", 70.6, 20)))
        assertEquals(listOf("a"), fresh(weighIn("a", 70.0, 8), weighIn("b", 70.0, 9, origin = "scale")))
        assertEquals(listOf("a"), fresh(weighIn("a", 70.0, 8), weighIn("b", 71.0, 8)))
        assertEquals(listOf("a", "b"), fresh(weighIn("a", 70.0, 8), weighIn("b", 70.0, 8, today.minusDays(1))))
    }

    @Test
    fun `dismissal is day and weight plus the health key`() {
        val entry = weighIn("a", 70.04, 8)
        assertEquals(setOf(healthKey(entry), "2026-01-03|70.0"), dismissalOf(saved(entry, healthKey(entry)), zone))
        assertEquals(setOf("2026-01-03|70.0"), dismissalOf(saved(entry), zone))
        assertEquals(setOf("2026-01-03|70.0"), dismissalOf(saved(entry, "gymup:bparam:1"), zone))
    }

    @Test
    fun `phone origin is recognised whatever its suffix`() {
        assertTrue(isPhoneOrigin("android"))
        assertTrue(isPhoneOrigin("com.android.healthconnect.phone.abc123"))
        assertFalse(isPhoneOrigin("com.google.android.apps.fitness"))
        assertFalse(isPhoneOrigin("com.android.healthconnect.controller"))
    }
}
