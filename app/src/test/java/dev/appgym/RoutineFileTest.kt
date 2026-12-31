package dev.appgym

import dev.appgym.data.db.DayFull
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.PlanExercise
import dev.appgym.data.db.PlanExerciseFull
import dev.appgym.data.db.Program
import dev.appgym.data.db.ProgramDay
import dev.appgym.data.db.ProgramFull
import dev.appgym.data.db.Rests
import dev.appgym.data.db.Tracks
import dev.appgym.data.repo.RoutineFile
import dev.appgym.data.repo.Template
import dev.appgym.data.repo.TemplateDay
import dev.appgym.data.repo.TemplateExercise
import dev.appgym.data.repo.UserError
import dev.appgym.data.repo.toTemplate
import dev.appgym.domain.Equipment
import dev.appgym.domain.Muscle
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineFileTest {
    private val minimal =
        """{"format":"gymstuff-rutina","version":1,"routines":[{"name":"A","days":[{"name":"D"}]}]}"""

    private fun error(text: String) = assertThrows(UserError::class.java) { RoutineFile.decode(text) }.message

    @Test
    fun `minimal file is decoded with default values`() {
        assertEquals(listOf(Template("A", days = listOf(TemplateDay("D")))), RoutineFile.decode(minimal))
    }

    @Test
    fun `encoded routines decode to the same`() {
        val item = TemplateExercise(
            name = "Remo", alias = "Row", muscle = "LATS", secondary = listOf("BICEPS"), equipment = "CABLE", target = "3x8-10",
            superset = 1, note = "Lento", tracks = Tracks(weight = false), rests = Rests(work = 90),
        )
        val routines = listOf(Template("A", "B", "STRENGTH", listOf(TemplateDay("D", "n", listOf(item)))))
        val text = RoutineFile.encode(routines)
        assertEquals(routines, RoutineFile.decode(text))
        assertTrue(text.contains("\"format\": \"gymstuff-rutina\""))
        assertTrue(text.contains("\"version\": 1"))
        assertTrue(!text.contains("\"key\""))
    }

    @Test
    fun `one side at a time and no rest between sides survive the round trip`() {
        val item = TemplateExercise(name = "Remo", muscle = "LATS", rests = Rests(sides = 0), unilateral = true)
        val routines = listOf(Template("A", days = listOf(TemplateDay("D", exercises = listOf(item)))))
        assertEquals(routines, RoutineFile.decode(RoutineFile.encode(routines)))
        // Un fichero de antes no los trae.
        val old = minimal.replace("\"name\":\"D\"", "\"name\":\"D\",\"exercises\":[{\"name\":\"Remo\",\"rests\":{\"work\":90}}]")
        val read = RoutineFile.decode(old).single().days.single().exercises.single()
        assertEquals(TemplateExercise(name = "Remo", rests = Rests(work = 90)), read)
    }

    @Test
    fun `byte order mark is ignored`() {
        assertEquals("A", RoutineFile.decode("\uFEFF$minimal").single().name)
    }

    @Test
    fun `other content is not a routine`() {
        val message = "El fichero no es una rutina de gymstuff."
        assertEquals(message, error("no es json"))
        assertEquals(message, error("[1]"))
        assertEquals(message, error("{}"))
        assertEquals(message, error(minimal.replace("gymstuff-rutina", "otro")))
        assertEquals(message, error(minimal.replace("\"name\":\"A\",", "")))
    }

    @Test
    fun `newer version is reported even if routines changed shape`() {
        assertEquals(
            "Esta rutina es de una versión más nueva de gymstuff. Actualiza la app.",
            error("""{"format":"gymstuff-rutina","version":2,"routines":{"otra":true}}"""),
        )
    }

    @Test
    fun `file without routines is rejected`() {
        val message = "El fichero no contiene ninguna rutina."
        assertEquals(message, error("""{"format":"gymstuff-rutina","version":1,"routines":[]}"""))
        assertEquals(message, error("""{"format":"gymstuff-rutina","version":1}"""))
    }

    @Test
    fun `program is exported in order with muscles only for custom exercises`() {
        fun planned(position: Int, exercise: Exercise, rests: Rests = Rests()) =
            PlanExerciseFull(PlanExercise(dayId = 1, exerciseId = exercise.id, position = position, rests = rests), exercise)

        val catalog = Exercise(id = 1, catalogKey = "Plank", name = "Plancha", alias = "Plank", muscle = Muscle.ABDOMINALS)
        val custom = Exercise(
            id = 2, name = "Remo", alias = "Row", muscle = Muscle.LATS, secondary = listOf(Muscle.BICEPS), equipment = Equipment.CABLE,
            unilateral = true,
        )
        val days = listOf(
            DayFull(ProgramDay(id = 2, programId = 1, name = "Dos", position = 1), emptyList()),
            DayFull(
                ProgramDay(id = 1, programId = 1, name = "Uno", position = 0),
                listOf(planned(1, custom, Rests(work = 60)), planned(0, catalog)),
            ),
        )
        val template = ProgramFull(Program(id = 1, name = "A"), days).toTemplate()

        assertEquals(listOf("Uno", "Dos"), template.days.map { it.name })
        val (first, second) = template.days[0].exercises
        assertEquals("Plank", first.key)
        assertEquals("Plancha", first.name)
        assertEquals("", first.alias)
        assertNull(first.muscle)
        assertNull(first.equipment)
        assertNull(first.rests)
        assertNull(second.key)
        assertEquals("Row", second.alias)
        assertEquals("LATS", second.muscle)
        assertEquals(listOf("BICEPS"), second.secondary)
        assertEquals("CABLE", second.equipment)
        assertEquals(Rests(work = 60), second.rests)
        assertTrue(second.unilateral)
    }

    @Test
    fun `bundled templates still decode`() {
        val text = File("src/main/assets/programs.json").readText()
        val templates = Json.decodeFromString<List<Template>>(text)
        assertTrue(templates.isNotEmpty())
        assertTrue(templates.flatMap { it.days }.flatMap { it.exercises }.all { it.key != null })
    }
}
