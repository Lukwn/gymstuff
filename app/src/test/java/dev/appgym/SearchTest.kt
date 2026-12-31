package dev.appgym

import dev.appgym.domain.Equipment
import dev.appgym.domain.MeasureType
import dev.appgym.domain.Muscle
import dev.appgym.domain.SearchText
import dev.appgym.domain.SessionText
import dev.appgym.domain.matches
import dev.appgym.domain.search
import dev.appgym.domain.searchWords
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private fun found(query: String, vararg texts: String?) = SearchText(*texts).matches(searchWords(query))

    @Test
    fun `no distingue tildes ni mayusculas`() {
        assertTrue(found("biceps", "Curl de Bíceps"))
        assertTrue(found("BÍCEPS", "curl de biceps"))
        assertFalse(found("remo", "Sentadilla"))
    }

    @Test
    fun `no cuentan guiones ni espacios`() {
        for (query in listOf("pullup", "pull-up", "pull up")) {
            for (name in listOf("Pull-Up", "Pullups", "Pull Up")) assertTrue("$query en $name", found(query, name))
        }
        assertTrue(found("tbar", "T-Bar Row"))
    }

    @Test
    fun `solo une palabras desde el principio de una y dentro de un texto`() {
        assertFalse(found("remorow", "Remo", "Row"))
        assertFalse(found("ullup", "Pull Up"))
        assertTrue(found("row remo", "Remo", null, "", "Row"))
    }

    @Test
    fun `una consulta vacia o solo de signos coincide con todo`() {
        assertEquals(emptyList<String>(), searchWords("  "))
        assertEquals(emptyList<String>(), searchWords(" - "))
        assertTrue(found("-"))
    }

    @Test
    fun `musculo, material y medida se encuentran en los dos idiomas`() {
        fun SearchText.both(vararg queries: String) = queries.forEach { assertTrue(it, matches(searchWords(it))) }
        Muscle.CHEST.search.both("pecho", "chest")
        Muscle.LOWER_BACK.search.both("lumbares", "lower back")
        Equipment.BODY_ONLY.search.both("peso corporal", "bodyweight")
        Equipment.E_Z_CURL_BAR.search.both("barra z", "e-z bar")
        MeasureType.THIGH_L.search.both("muslo izq.", "left thigh")
        assertFalse(Muscle.ABDUCTORS.search.matches(searchWords("adductors")))
    }

    private val session = SessionText("Torso Tracción", LocalDate.of(2025, 12, 25))

    @Test
    fun `un entreno se encuentra por su nombre y por su dia`() {
        val queries = listOf(
            "traccion", "TORSO", "jue", "jueves", "25 dic", "25 de diciembre", "dic 2025", "25/12", "25-12-25", "25.12.2025",
            "25/12/2025", "torso dic",
        )
        for (query in queries) assertTrue(query, session.matches(query))
    }

    @Test
    fun `los numeros de la fecha cuentan enteros`() {
        for (query in listOf("2 dic", "viernes", "25/11", "25/12/24", "torso nov", "pierna dic")) assertFalse(query, session.matches(query))
        assertFalse(SessionText("Torso", LocalDate.of(2025, 12, 12)).matches("25 dic"))
    }

    @Test
    fun `una consulta vacia encuentra cualquier entreno`() {
        assertTrue(session.matches(""))
        assertTrue(session.matches("   "))
    }
}
