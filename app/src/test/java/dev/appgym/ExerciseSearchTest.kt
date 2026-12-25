package dev.appgym

import dev.appgym.data.db.Exercise
import dev.appgym.domain.Equipment
import dev.appgym.domain.Muscle
import dev.appgym.ui.library.Filters
import dev.appgym.ui.library.ListScope
import dev.appgym.ui.library.index
import dev.appgym.ui.library.search
import org.junit.Assert.assertEquals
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
}
