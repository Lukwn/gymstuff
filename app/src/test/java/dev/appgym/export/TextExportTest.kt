package dev.appgym.export

import dev.appgym.data.db.BodyMeasure
import dev.appgym.data.export.DETAILED_WORKOUTS
import dev.appgym.data.export.ExportFormat
import dev.appgym.data.repo.RoutineFile
import dev.appgym.domain.Effort
import dev.appgym.domain.MeasureType
import dev.appgym.domain.WeightUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextExportTest {
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject
    private fun JsonObject.first(key: String) = getValue(key).jsonArray.first().jsonObject

    @Test
    fun `csv keeps the previous format`() {
        val history = history(
            listOf(
                workout(
                    TODAY,
                    entry(bench, set(62.555, 8.0, Effort.HIGH, note = "lento, \"sin\" rebote"), set(null, 12.0, Effort.WARMUP, group = 1)),
                    name = "=Torso",
                )
            ),
            workoutNotes = true,
        )
        val header = "\uFEFFfecha,entreno,ejercicio,nº serie,peso kg,reps,tiempo s,distancia m,esfuerzo,nota,grupo\r\n"
        assertEquals(
            header +
                "2026-12-25 18:00,'=Torso,Press banca,1,62.56,8,,,Alto,\"lento, \"\"sin\"\" rebote\",\r\n" +
                "2026-12-25 18:00,'=Torso,Press banca,2,,12,,,Calent.,,1\r\n",
            history.text(ExportFormat.CSV),
        )
    }

    @Test
    fun `csv without workout notes keeps the column empty`() {
        val text = history(listOf(workout(TODAY, entry(bench, set(note = "secreto"))))).text(ExportFormat.CSV)
        assertTrue(text.endsWith("Press banca,1,60,10,,,,,\r\n"))
        assertFalse(text.contains("secreto"))
    }

    @Test
    fun `json always has every key and stores kilograms`() {
        val root = json(history(listOf(workout(TODAY, entry(bench, set(effort = Effort.WARMUP)))), WeightUnit.LB).text(ExportFormat.JSON))
        assertEquals("gymstuff-historial", root.getValue("format").jsonPrimitive.content)
        assertEquals(
            setOf("format", "version", "exportedAt", "period", "units", "included", "exercises", "workouts", "measures", "personalNotes"),
            root.keys,
        )
        assertEquals(JsonNull, root["measures"])
        assertEquals(JsonNull, root["personalNotes"])
        assertEquals("kg", root.getValue("units").jsonObject.getValue("weight").jsonPrimitive.content)
        assertEquals(JsonNull, root.first("exercises")["note"])
        assertEquals(JsonNull, root.first("exercises")["alias"])
        val workout = root.first("workouts")
        assertEquals(
            setOf("id", "name", "routine", "status", "startedAt", "finishedAt", "durationSec", "workSets", "volumeKg", "note", "exercises"),
            workout.keys,
        )
        assertEquals(JsonNull, workout["note"])
        assertTrue(workout.getValue("startedAt").jsonPrimitive.content.startsWith("2026-12-25T18:00:00"))
        val set = workout.first("exercises").first("sets")
        assertEquals(setOf("weightKg", "reps", "timeSec", "distanceM", "effort", "warmup", "group", "completedAt", "note"), set.keys)
        assertEquals("60.0", set.getValue("weightKg").jsonPrimitive.content)
        assertEquals(JsonNull, set["effort"])
        assertEquals("true", set.getValue("warmup").jsonPrimitive.content)
    }

    @Test
    fun `json separates no measures from measures not requested`() {
        val root = json(history(emptyList(), measures = emptyList(), notes = emptyList()).text(ExportFormat.JSON))
        assertEquals(0, root.getValue("measures").jsonArray.size)
        assertEquals(0, root.getValue("personalNotes").jsonArray.size)
        val weighed = history(emptyList(), WeightUnit.LB, measures = listOf(BodyMeasure(type = MeasureType.BODY_WEIGHT, value = 80.0, measuredAt = at(TODAY))))
        assertEquals("80.0", json(weighed.text(ExportFormat.JSON)).first("measures").getValue("value").jsonPrimitive.content)
    }

    @Test
    fun `json with hostile text can be read back`() {
        val root = json(hostileHistory().text(ExportFormat.JSON))
        val name = root.first("workouts").getValue("name").jsonPrimitive.content
        assertTrue(name.contains("<script>x</script> & b | c\r\nd\ne =1+1 _x0041_ \u0001 \uD83C\uDFCB"))
    }

    @Test
    fun `html has no scripts or external resources and escapes user text`() {
        val html = hostileHistory().text(ExportFormat.HTML)
        listOf("<script", "http://", "https://", "src=").forEach { assertFalse(it, html.contains(it)) }
        assertTrue(html.contains("&lt;script&gt;x&lt;/script&gt; &amp; b | c"))
        assertTrue(html.contains("&quot;a&quot;"))
        assertTrue(html.contains("&#39;z&#39;"))
        assertFalse(html.contains('\u0001'))
        assertTrue(html.contains("default-src 'none'"))
    }

    @Test
    fun `markdown routine example can be imported`() {
        val markdown = hostileHistory().text(ExportFormat.MARKDOWN)
        val block = markdown.substringAfter("```json\n").substringBefore("\n```")
        assertEquals(1, RoutineFile.decode(block).size)
    }

    @Test
    fun `markdown tables and lines survive hostile text`() {
        val lines = hostileHistory().text(ExportFormat.MARKDOWN).lines()
        val pipe = Regex("""(?<!\\)\|""")
        var columns = 0
        var tables = 0
        lines.forEach { line ->
            if (!line.startsWith("|")) columns = 0
            else {
                val found = pipe.findAll(line).count()
                if (columns == 0) {
                    columns = found
                    tables++
                }
                assertEquals(line, columns, found)
            }
        }
        assertEquals(4, tables)
        assertEquals(
            listOf(
                "## Cómo leer estos datos", "## Resumen", "## Entrenos", "## Medidas corporales", "## Notas personales",
                "## Si se pide una rutina para importar",
            ),
            lines.filter { it.startsWith("## ") },
        )
        assertEquals(1, lines.count { it.startsWith("### ") })
        assertEquals(2, lines.count { it.startsWith("```") })
    }

    @Test
    fun `markdown details only the most recent workouts`() {
        val workouts = (DETAILED_WORKOUTS + 2 downTo 1).map { workout(TODAY.minusDays(it.toLong()), entry(bench, set())) }
        val markdown = history(workouts).text(ExportFormat.MARKDOWN)
        assertEquals(DETAILED_WORKOUTS, markdown.lines().count { it.startsWith("### ") })
        assertTrue(markdown.contains("Hay 2 entrenos anteriores que no se detallan; sí cuentan en las tablas."))
        assertTrue(markdown.contains("- Entrenos: ${DETAILED_WORKOUTS + 2}\n"))
        assertFalse(markdown.contains("### ${TODAY.minusDays(DETAILED_WORKOUTS + 2L)}"))
    }

    @Test
    fun `markdown writes warmups groups and effort`() {
        val history = history(
            listOf(
                workout(
                    TODAY,
                    entry(bench, set(40.0, effort = Effort.WARMUP), set(62.5, 8.0, Effort.HIGH), target = "3x8-10", superset = 1),
                    entry(curl, set(12.0, group = 1), set(12.0, group = 1), set(null, 12.0)),
                )
            )
        )
        val markdown = history.text(ExportFormat.MARKDOWN)
        assertTrue(markdown.contains("### 2026-12-25 · Torso A · 1 h 5 min\n"))
        assertTrue(markdown.contains("- Press banca [3x8-10] SS1: C 40×10; 62,5×8 Alto\n"))
        assertTrue(markdown.contains("- Curl a una mano: 12×10 + 12×10; 12 reps\n"))
    }
}
