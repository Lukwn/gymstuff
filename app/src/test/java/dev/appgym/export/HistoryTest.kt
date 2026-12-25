package dev.appgym.export

import dev.appgym.data.export.ExportFormat
import dev.appgym.domain.Effort
import dev.appgym.domain.Muscle
import dev.appgym.domain.Period
import dev.appgym.domain.WorkoutStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

class HistoryTest {
    private val done = workout(
        TODAY.minusDays(7),
        entry(bench, set(100.0, 5.0, Effort.WARMUP), set(60.0, 10.0)),
        entry(curl, set(10.0, group = 1), set(10.0, group = 1), set(12.0)),
        entry(bench, set(60.0, 6.0)),
    )
    private val active = workout(TODAY, entry(bench, set(200.0, 1.0)), name = "Ahora", status = WorkoutStatus.ACTIVE, minutes = null)

    @Test
    fun `warmups and groups are counted as agreed`() {
        val history = history(listOf(done))
        assertEquals(4, history.totals.sets)
        assertEquals(1280.0, history.totals.volumeKg, 1e-9)
        val press = history.summaries.first { it.exercise.id == bench.id }
        assertEquals(1, press.sessions)
        assertEquals(2, press.series)
        assertEquals(60.0, press.records.maxWeight!!, 1e-9)
        assertEquals(2.0, history.muscles.getValue(Muscle.CHEST), 1e-9)
        assertEquals(1.0, history.muscles.getValue(Muscle.TRICEPS), 1e-9)
        assertEquals(2.0, history.muscles.getValue(Muscle.BICEPS), 1e-9)
        assertEquals(listOf(null, 1), history.log.single().exercises[0].seriesNumbers())
        assertEquals(listOf(1, 1, 2), history.log.single().exercises[1].seriesNumbers())
    }

    @Test
    fun `active workout is listed but not counted`() {
        val empty = workout(TODAY, entry(bench), name = "Vacío", status = WorkoutStatus.ACTIVE)
        val history = history(listOf(done, active, empty, workout(TODAY, name = "Sin nada")))
        assertEquals(3, history.log.size)
        assertEquals(2, history.totals.workouts)
        assertEquals(4, history.totals.sets)
        assertEquals(60.0, history.summaries.first { it.exercise.id == bench.id }.records.maxWeight!!, 1e-9)
        assertTrue(history.text(ExportFormat.MARKDOWN).contains("· Ahora · en curso"))
        assertTrue(history.contents(ExportFormat.XLSX).contains("En curso"))
        assertTrue(history.text(ExportFormat.HTML).contains("En curso"))
        assertTrue(history.text(ExportFormat.JSON).contains("\"status\": \"ACTIVE\""))
    }

    @Test
    fun `range of everything starts at the first workout`() {
        assertEquals(TODAY.minusDays(7), history(listOf(done)).range.from)
        assertEquals(TODAY.minusDays(29), history(listOf(done), period = Period.MONTH).range.from)
        assertEquals(TODAY, history(emptyList()).range.from)
    }

    private val secrets = listOf("NOTA-EJERCICIO", "NOTA-SERIE", "NOTA-ENTRADA", "NOTA-ENTRENO", "NOTA-MEDIDA", "TITULO-NOTA", "NOTA-PERSONAL")

    @Test
    fun `nothing private is exported unless requested`() {
        val history = hostileHistory(included = false)
        ExportFormat.entries.forEach { format ->
            val text = history.contents(format)
            (secrets + "83.21" + "83,21" + "WAIST").forEach { assertFalse("$format $it", text.contains(it)) }
        }
    }

    @Test
    fun `requested notes and measures are exported`() {
        val history = hostileHistory()
        ExportFormat.entries.forEach { format ->
            val text = history.contents(format)
            // El CSV solo lleva series.
            val expected = if (format == ExportFormat.CSV) listOf("NOTA-SERIE") else secrets
            expected.forEach { assertTrue("$format $it", text.contains(it)) }
        }
    }

    @Test
    fun `large history is written in every format`() {
        val workouts = (2000 downTo 1).map { day ->
            workout(TODAY.minusDays(day.toLong()), *Array(6) { entry(if (it % 2 == 0) bench else curl, set(), set(), set(), set()) })
        }
        val history = history(workouts)
        ExportFormat.entries.forEach { format ->
            val bytes: ByteArray
            val millis = measureTimeMillis { bytes = history.bytes(format) }
            println("$format: $millis ms, ${bytes.size} bytes")
            assertTrue("$format tardó $millis ms", millis < 20_000)
            val text = if (format == ExportFormat.XLSX) unzip(bytes).getValue("xl/worksheets/sheet2.xml") else bytes.toString(Charsets.UTF_8)
            val expected = when (format) {
                ExportFormat.XLSX -> "<row " to 48_001
                ExportFormat.CSV -> "\r\n" to 48_001
                ExportFormat.JSON -> "\"weightKg\"" to 48_000
                ExportFormat.HTML -> "<article>" to 2000
                ExportFormat.MARKDOWN -> "\n### " to 60
            }
            assertEquals("$format", expected.second, text.windowedCount(expected.first))
        }
    }

    private fun String.windowedCount(part: String): Int {
        var count = 0
        var i = indexOf(part)
        while (i >= 0) {
            count++
            i = indexOf(part, i + part.length)
        }
        return count
    }
}
