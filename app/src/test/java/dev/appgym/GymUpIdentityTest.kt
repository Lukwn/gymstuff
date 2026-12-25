package dev.appgym

import dev.appgym.domain.GymUpIdentity
import dev.appgym.domain.GymUpIdentity.CustomExercise
import dev.appgym.domain.GymUpIdentity.Measure
import dev.appgym.domain.GymUpIdentity.Note
import dev.appgym.domain.GymUpIdentity.Program
import dev.appgym.domain.GymUpIdentity.Training
import dev.appgym.domain.MeasureType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GymUpIdentityTest {
    private val hour = 60 * 60 * 1000L
    private val start = 1_700_000_000_000L

    private fun training(id: Long = 5, at: Long = start, name: String = "Pierna", planned: Boolean = false) =
        Training(id, at, name, planned)

    private fun known(
        rowId: Long,
        key: String = "gymup:training:5:$start",
        startedAt: Long = start,
        name: String = "Pierna",
        planned: Boolean = false,
    ) = GymUpIdentity.knownTraining(key, rowId, startedAt, name, planned)!!

    private fun rows(incoming: List<Training>, vararg known: GymUpIdentity.KnownTraining) =
        GymUpIdentity.matchTrainings(incoming, known.toList()).map { it?.rowId }

    @Test
    fun `workout with the same id and start is the same even if edited here`() {
        val edited = known(1, startedAt = start + 100 * hour, name = "Otro nombre")
        assertEquals(listOf(1L), rows(listOf(training()), edited))
    }

    @Test
    fun `legacy workout key compares with the current start`() {
        assertEquals(listOf(1L), rows(listOf(training()), known(1, key = "gymup:training:5")))
        assertEquals(listOf(null), rows(listOf(training()), known(1, key = "gymup:training:5", startedAt = start + 48 * hour)))
    }

    @Test
    fun `same id within a day is the same workout`() {
        assertEquals(listOf(1L), rows(listOf(training(at = start + 23 * hour, name = "x")), known(1)))
        assertEquals(listOf(null), rows(listOf(training(at = start + 24 * hour)), known(1)))
    }

    @Test
    fun `planned workout can move if id and name match`() {
        val later = start + 72 * hour
        assertEquals(listOf(1L), rows(listOf(training(at = later)), known(1, planned = true)))
        assertEquals(listOf(1L), rows(listOf(training(at = later, planned = true)), known(1)))
        assertEquals(listOf(null), rows(listOf(training(at = later, name = "x", planned = true)), known(1)))
    }

    @Test
    fun `different id needs the same start and name`() {
        assertEquals(listOf(1L), rows(listOf(training(id = 9)), known(1)))
        assertEquals(listOf(null), rows(listOf(training(id = 9, name = "Pecho")), known(1)))
        assertEquals(listOf(null), rows(listOf(training(id = 9, at = start + 1)), known(1)))
    }

    @Test
    fun `other history reusing the id is a different workout`() {
        assertEquals(listOf(null), rows(listOf(training(at = start + 1000 * hour, name = "Espalda")), known(1)))
        assertEquals(listOf(null), rows(listOf(training(at = start + 1000 * hour)), known(1, key = "gymup:training:5")))
    }

    @Test
    fun `exact matches are resolved before loose ones and each row is used once`() {
        val incoming = listOf(training(at = start + hour), training())
        assertEquals(listOf(null, 1L), rows(incoming, known(1)))
        // Dos entrenos del mismo fichero con igual inicio y nombre: entran los dos.
        assertEquals(listOf(1L, null), rows(listOf(training(), training(id = 6)), known(1)))
    }

    @Test
    fun `keys are written with their source content`() {
        assertEquals("gymup:training:5:10", GymUpIdentity.trainingKey(5, 10))
        assertEquals("gymup:program:5:0", GymUpIdentity.programKey(5, null))
        assertEquals("gymup:day:7:10:5", GymUpIdentity.dayKey(7, 10, 5))
        assertEquals("gymup:exercise:3:jalon al pecho", GymUpIdentity.exerciseKey(3, "  Jalón   al\tPecho "))
        assertEquals("gymup:exercise:3", GymUpIdentity.factoryKey(3))
        assertEquals("gymup:bparam:2:WAIST:10", GymUpIdentity.measureKey(2, MeasureType.WAIST, 10))
        assertEquals("gymup:note:4:0", GymUpIdentity.noteKey(4, null))
    }

    @Test
    fun `repeated keys get a suffix that does not change what they mean`() {
        val used = mutableSetOf("gymup:day:3:0:1")
        assertEquals("gymup:day:3:0:1:2", GymUpIdentity.unique("gymup:day:3:0:1", used))
        assertEquals("gymup:day:3:0:1:3", GymUpIdentity.unique("gymup:day:3:0:1", used))
        assertEquals(3L, GymUpIdentity.knownDay("gymup:day:3:0:1:2", 1, 1)!!.id)
        assertEquals(10L, known(1, key = "gymup:training:5:10:2").start)
    }

    @Test
    fun `keys of other types or apps are ignored`() {
        assertNull(GymUpIdentity.knownTraining("gymup:note:5", 1, 0, "", false))
        assertNull(GymUpIdentity.knownTraining(null, 1, 0, "", false))
        assertNull(GymUpIdentity.knownNote("otra:note:5", 1, 0, "", ""))
    }

    private fun program(key: String, createdAt: Long = 100, name: String = "Fuerza") =
        GymUpIdentity.knownProgram(key, 1, createdAt, name)!!

    private fun matches(incoming: Program, known: GymUpIdentity.KnownProgram) =
        GymUpIdentity.matchPrograms(listOf(incoming), listOf(known)).single() != null

    @Test
    fun `program is recognised by id and adding time`() {
        assertEquals(true, matches(Program(5, 100, "Renombrada"), program("gymup:program:5:100", createdAt = 7)))
        assertEquals(false, matches(Program(5, 200, "Fuerza"), program("gymup:program:5:100")))
        assertEquals(true, matches(Program(5, 100, "x"), program("gymup:program:5")))
        assertEquals(false, matches(Program(5, 200, "Fuerza"), program("gymup:program:5")))
    }

    @Test
    fun `program without adding time is recognised by name`() {
        assertEquals(true, matches(Program(5, null, "Fuerza"), program("gymup:program:5")))
        assertEquals(false, matches(Program(5, null, "Otra"), program("gymup:program:5")))
        assertEquals(true, matches(Program(5, null, "Fuerza"), program("gymup:program:5:0")))
        assertEquals(false, matches(Program(5, null, "Otra"), program("gymup:program:5:0")))
        assertEquals(false, matches(Program(5, null, "Fuerza"), program("gymup:program:5:100")))
    }

    @Test
    fun `program with another id needs adding time and name`() {
        assertEquals(true, matches(Program(8, 100, "Fuerza"), program("gymup:program:5:100")))
        assertEquals(false, matches(Program(8, 100, "Otra"), program("gymup:program:5:100")))
        assertEquals(false, matches(Program(8, null, "Fuerza"), program("gymup:program:5:0")))
    }

    @Test
    fun `day only matches inside the same program`() {
        val known = listOf(
            GymUpIdentity.knownDay("gymup:day:7", 1, 10)!!,
            GymUpIdentity.knownDay("gymup:day:8:100:5", 2, 10)!!,
            GymUpIdentity.knownDay("gymup:day:9:100:5", 3, 11)!!,
        )
        assertEquals(listOf(1L, 2L, null), GymUpIdentity.matchDays(listOf(7, 8, 9), 10, known).map { it?.rowId })
        assertEquals(listOf(null), GymUpIdentity.matchDays(listOf(7), 12, known))
    }

    private fun exercise(key: String, name: String, rowId: Long = 1) = GymUpIdentity.knownExercise(key, rowId, name)!!

    private fun rowsOf(incoming: List<CustomExercise>, vararg known: GymUpIdentity.KnownExercise) =
        GymUpIdentity.matchExercises(incoming, known.toList()).map { it?.rowId }

    @Test
    fun `custom exercise is recognised by its normalised name`() {
        val renamed = exercise("gymup:exercise:3:jalon al pecho", "Renombrado")
        assertEquals(listOf(1L), rowsOf(listOf(CustomExercise(3, "Jalón al  pecho")), renamed))
        assertEquals(listOf(1L), rowsOf(listOf(CustomExercise(9, "JALÓN AL PECHO")), renamed))
        assertEquals(listOf(1L), rowsOf(listOf(CustomExercise(3, "jalón")), exercise("gymup:exercise:3", "Jalon")))
    }

    @Test
    fun `same id with another name is another exercise`() {
        val incoming = listOf(CustomExercise(3, "Remo"))
        assertEquals(listOf(null), rowsOf(incoming, exercise("gymup:exercise:3:jalon", "Remo")))
        assertEquals(listOf(null), rowsOf(incoming, exercise("gymup:exercise:3", "Jalón")))
    }

    @Test
    fun `same id is preferred and names may contain colons`() {
        val other = exercise("gymup:exercise:8:press: banca", "x", rowId = 1)
        val same = exercise("gymup:exercise:3:press: banca", "x", rowId = 2)
        assertEquals(listOf(2L), rowsOf(listOf(CustomExercise(3, "Press: banca")), other, same))
        assertEquals(listOf(1L, 2L), rowsOf(listOf(CustomExercise(9, "Press: banca"), CustomExercise(3, "Press: banca")), other, same))
    }

    @Test
    fun `custom exercise without a key is recognised by name`() {
        val unkeyed = GymUpIdentity.unkeyedExercise(1, "Jalón al pecho")
        assertEquals(listOf(1L), rowsOf(listOf(CustomExercise(3, "jalon al  pecho")), unkeyed))
        assertEquals(listOf(null), rowsOf(listOf(CustomExercise(3, "Remo")), unkeyed))
    }

    @Test
    fun `keyed exercise is preferred over one without a key`() {
        val keyed = exercise("gymup:exercise:8:remo", "Remo", rowId = 1)
        val unkeyed = GymUpIdentity.unkeyedExercise(2, "Remo")
        assertEquals(listOf(1L), rowsOf(listOf(CustomExercise(3, "Remo")), keyed, unkeyed))
        assertEquals(listOf(1L, 2L), rowsOf(listOf(CustomExercise(3, "Remo"), CustomExercise(4, "Remo")), keyed, unkeyed))
    }

    private fun measure(key: String, date: Long = 100, value: Double = 80.0) =
        GymUpIdentity.knownMeasure(key, 1, MeasureType.WAIST, date, value)!!

    private fun matches(incoming: Measure, known: GymUpIdentity.KnownMeasure) =
        GymUpIdentity.matchMeasures(listOf(incoming), listOf(known)).single() != null

    @Test
    fun `measure needs id, type and date`() {
        val edited = measure("gymup:bparam:2:WAIST:100", date = 999, value = 1.0)
        assertEquals(true, matches(Measure(2, MeasureType.WAIST, 100, 80.0), edited))
        assertEquals(false, matches(Measure(2, MeasureType.HIPS, 100, 80.0), edited))
        assertEquals(false, matches(Measure(2, MeasureType.WAIST, 101, 80.0), edited))
        assertEquals(true, matches(Measure(2, MeasureType.WAIST, 100, 90.0), measure("gymup:bparam:2")))
        assertEquals(false, matches(Measure(2, MeasureType.WAIST, 100, 80.0), measure("gymup:bparam:2", date = 101)))
    }

    @Test
    fun `measure with another id needs the value too and rows are used once`() {
        val known = measure("gymup:bparam:2")
        assertEquals(true, matches(Measure(7, MeasureType.WAIST, 100, 80.0), known))
        assertEquals(false, matches(Measure(7, MeasureType.WAIST, 100, 81.0), known))
        val twice = listOf(Measure(7, MeasureType.WAIST, 100, 80.0), Measure(2, MeasureType.WAIST, 100, 80.0))
        assertEquals(listOf(null, 1L), GymUpIdentity.matchMeasures(twice, listOf(known)).map { it?.rowId })
    }

    private fun note(key: String, updatedAt: Long = 100, title: String = "T", text: String = "a") =
        GymUpIdentity.knownNote(key, 1, updatedAt, title, text)!!

    private fun matches(incoming: Note, known: GymUpIdentity.KnownNote) =
        GymUpIdentity.matchNotes(listOf(incoming), listOf(known)).single() != null

    @Test
    fun `note is recognised by id and adding time`() {
        val edited = note("gymup:note:4:100", updatedAt = 500, title = "Nuevo", text = "b")
        assertEquals(true, matches(Note(4, 100, "T", "a"), edited))
        assertEquals(false, matches(Note(4, 200, "Nuevo", "b"), edited))
        assertEquals(true, matches(Note(4, 100, "x", "y"), note("gymup:note:4")))
        assertEquals(true, matches(Note(4, 200, "T", "a"), note("gymup:note:4")))
        assertEquals(false, matches(Note(4, 200, "x", "y"), note("gymup:note:4")))
    }

    @Test
    fun `note without adding time needs the same content`() {
        assertEquals(true, matches(Note(4, null, "T", "a"), note("gymup:note:4")))
        assertEquals(true, matches(Note(4, null, "T", "a"), note("gymup:note:4:0")))
        assertEquals(false, matches(Note(4, null, "T", "b"), note("gymup:note:4:0")))
        assertEquals(false, matches(Note(9, null, "T", "a"), note("gymup:note:4:0")))
    }

    @Test
    fun `note with another id needs adding time and content`() {
        assertEquals(true, matches(Note(9, 100, "T", "a"), note("gymup:note:4:100")))
        assertEquals(false, matches(Note(9, 100, "T", "b"), note("gymup:note:4:100")))
        assertEquals(false, matches(Note(9, 200, "T", "a"), note("gymup:note:4:100")))
    }
}
