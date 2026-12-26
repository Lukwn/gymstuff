package dev.appgym

import dev.appgym.data.db.Exercise
import dev.appgym.domain.Equipment
import dev.appgym.domain.Muscle
import dev.appgym.ui.library.Filters
import dev.appgym.ui.library.ListScope
import dev.appgym.ui.library.groupAt
import dev.appgym.ui.library.groups
import dev.appgym.ui.library.headerIndex
import dev.appgym.ui.library.index
import dev.appgym.ui.library.isGrouped
import dev.appgym.ui.library.search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseSearchTest {
    private val all = index(
        listOf(
            Exercise(1, name = "Curl martillo", nameEn = "Hammer Curls", muscle = Muscle.BICEPS, equipment = Equipment.DUMBBELL),
            Exercise(2, name = "Estiramiento de bíceps", muscle = Muscle.BICEPS),
            Exercise(3, name = "Sentadilla", muscle = Muscle.QUADRICEPS, equipment = Equipment.BARBELL),
            Exercise(4, name = "Curl viejo", muscle = Muscle.BICEPS, isArchived = true),
        ),
    )

    private fun ids(query: String, filters: Filters = Filters(), recent: List<Long> = emptyList()) =
        search(all, recent, query, filters).map { it.id }

    @Test
    fun `busca sin tildes y pone primero los que coinciden por nombre`() = assertEquals(listOf(2L, 1L), ids("biceps"))

    @Test
    fun `combina palabras de nombre, equipo e ingles`() {
        assertEquals(listOf(1L), ids("mancuernas curl"))
        assertEquals(listOf(1L), ids("hammer"))
    }

    @Test
    fun `los archivados solo salen con su filtro`() {
        assertEquals(listOf(1L), ids("curl"))
        assertEquals(listOf(4L), ids("curl", Filters(ListScope.ARCHIVED)))
    }

    @Test
    fun `recientes respeta el orden de uso`() = assertEquals(listOf(3L, 1L), ids("", Filters(ListScope.RECENT), listOf(3, 1)))

    private fun grouped(recent: List<Long> = emptyList()) = groups(search(all, recent, "", Filters()), recent)

    @Test
    fun `agrupa en el orden de los musculos y sin grupos vacios`() =
        assertEquals(listOf(Muscle.BICEPS, Muscle.QUADRICEPS), grouped().map { it.muscle })

    @Test
    fun `dentro de un grupo van primero los recientes y luego por nombre`() {
        val plain = grouped().first()
        assertEquals(listOf(1L, 2L), plain.items.map { it.id })
        assertEquals(0, plain.used)
        val used = grouped(listOf(3, 2)).first()
        assertEquals(listOf(2L, 1L), used.items.map { it.id })
        assertEquals(1, used.used)
        val both = grouped(listOf(2, 1)).first()
        assertEquals(listOf(2L, 1L), both.items.map { it.id })
        assertEquals(2, both.used)
    }

    @Test
    fun `solo se agrupa sin texto, ambito ni musculo`() {
        assertTrue(isGrouped("", Filters()))
        assertTrue(isGrouped(" ", Filters(equipment = Equipment.DUMBBELL)))
        assertFalse(isGrouped("curl", Filters()))
        assertFalse(isGrouped("", Filters(ListScope.FAVORITES)))
        assertFalse(isGrouped("", Filters(muscle = Muscle.BICEPS)))
    }

    @Test
    fun `cabeceras y filas cuadran con grupos abiertos y cerrados`() {
        val groups = grouped()
        assertEquals(1, groups.headerIndex(Muscle.BICEPS, emptySet()))
        assertEquals(2, groups.headerIndex(Muscle.QUADRICEPS, emptySet()))
        val open = setOf(Muscle.BICEPS)
        assertEquals(4, groups.headerIndex(Muscle.QUADRICEPS, open))
        assertNull(groups.groupAt(0, open))
        assertEquals(Muscle.BICEPS, groups.groupAt(1, open))
        assertEquals(Muscle.BICEPS, groups.groupAt(3, open))
        assertEquals(Muscle.QUADRICEPS, groups.groupAt(4, open))
        assertNull(groups.groupAt(5, open))
        assertEquals(Muscle.QUADRICEPS, groups.groupAt(2, emptySet()))
    }
}
