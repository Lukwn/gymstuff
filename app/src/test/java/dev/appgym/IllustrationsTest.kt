package dev.appgym

import androidx.compose.ui.graphics.Color
import dev.appgym.domain.IllustrationGroup
import dev.appgym.domain.IllustrationItem
import dev.appgym.domain.Illustrations
import dev.appgym.domain.choosing
import dev.appgym.domain.exerciseKey
import dev.appgym.domain.planKey
import dev.appgym.domain.workoutKey
import dev.appgym.ui.components.illustrationMatrix
import dev.appgym.ui.library.othersText
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IllustrationsTest {
    private val art = Illustrations(
        groups = listOf(IllustrationGroup("Polea alta", listOf("recta", "cuerda", "asa").map { IllustrationItem(it, "Agarre $it") })),
        exercises = mapOf("Pushdown" to "recta", "Viejo" to "retirada"),
    )

    private fun shown(vararg picks: Pair<String, String>, catalogKey: String? = "Pushdown", entry: String? = workoutKey(3)) =
        art.copy(picks = mapOf(*picks)).resolve(1, catalogKey, entry)

    @Test
    fun `manda la entrada, luego el ejercicio y luego el catálogo`() {
        val exercise = exerciseKey(1) to "cuerda"
        assertEquals("recta", shown())
        assertEquals("cuerda", shown(exercise))
        assertEquals("asa", shown(exercise, workoutKey(3) to "asa"))
        assertEquals("asa", shown(exercise, planKey(3) to "asa", entry = planKey(3)))
        assertEquals("cuerda", shown(exercise, workoutKey(3) to "asa", entry = null))
        assertEquals("cuerda", shown(exercise, planKey(3) to "asa", workoutKey(4) to "asa"))
    }

    @Test
    fun `sin nada que enseñar queda el muñeco`() {
        assertNull(shown(catalogKey = null))
        assertNull(shown(catalogKey = "Otro"))
        assertNull(shown(catalogKey = "Viejo"))
        assertNull(Illustrations().resolve(1, "Pushdown"))
    }

    @Test
    fun `elegir el muñeco corta la cadena`() {
        assertNull(shown(exerciseKey(1) to Illustrations.NONE))
        assertNull(shown(exerciseKey(1) to "cuerda", workoutKey(3) to Illustrations.NONE))
        assertEquals("asa", shown(exerciseKey(1) to Illustrations.NONE, workoutKey(3) to "asa"))
    }

    @Test
    fun `una ilustración que ya no existe se ignora`() {
        assertEquals("cuerda", shown(exerciseKey(1) to "cuerda", workoutKey(3) to "retirada"))
        assertEquals("recta", shown(exerciseKey(1) to "retirada"))
        assertNull(art.copy(picks = mapOf(workoutKey(3) to "retirada")).picked(workoutKey(3)))
    }

    @Test
    fun `cambiar la general llega a las filas sin elección y respeta las demás`() {
        val picks = mapOf(workoutKey(3) to "asa", exerciseKey(2) to "asa", workoutKey(9) to "asa")
        val next = art.copy(picks = picks.choosing(exerciseKey(1), "cuerda"))
        assertEquals("asa", next.resolve(1, "Pushdown", workoutKey(3)))
        assertEquals("cuerda", next.resolve(1, "Pushdown", workoutKey(4)))

        val all = picks.choosing(exerciseKey(1), "cuerda", clear = listOf(workoutKey(3)))
        assertEquals("cuerda", art.copy(picks = all).resolve(1, "Pushdown", workoutKey(3)))
        assertEquals(mapOf(exerciseKey(1) to "cuerda", exerciseKey(2) to "asa", workoutKey(9) to "asa"), all)
    }

    @Test
    fun `solo estorban las filas que seguirían viéndose distintas`() {
        val chosen = art.copy(
            picks = mapOf(
                workoutKey(1) to "asa", workoutKey(2) to "cuerda", planKey(3) to "retirada", planKey(4) to Illustrations.NONE,
            ),
        )
        val rows = listOf(workoutKey(1), workoutKey(2), planKey(3), planKey(4), workoutKey(5))
        assertEquals(listOf(workoutKey(1), planKey(4)), chosen.overriding(rows, "cuerda"))
        assertEquals(listOf(workoutKey(1), workoutKey(2)), chosen.overriding(rows, null))
    }

    @Test
    fun `elegir null quita la elección`() {
        val picks = mapOf(exerciseKey(1) to "asa", workoutKey(3) to "cuerda")
        assertEquals(mapOf(workoutKey(3) to "cuerda"), picks.choosing(exerciseKey(1), null))
    }

    @Test
    fun `el aviso de las otras elegidas cuenta entrenos y días`() {
        val end = " Puedes cambiarla también ahí o dejarla como está."
        assertEquals(
            "En 2 entrenos y 1 día de rutina elegiste otra ilustración, incluido este entreno.$end",
            othersText(listOf(workoutKey(1), workoutKey(2), planKey(3)), workoutKey(1)),
        )
        assertEquals("En 1 entreno elegiste otra ilustración.$end", othersText(listOf(workoutKey(1)), null))
        assertEquals("En 3 días de rutina elegiste otra ilustración.$end", othersText((1L..3L).map(::planKey), workoutKey(1)))
        assertEquals(
            "En 1 entreno y 1 día de rutina elegiste otra ilustración, incluido este día.$end",
            othersText(listOf(workoutKey(1), planKey(1)), planKey(1)),
        )
        assertEquals(
            "En este entreno elegiste otra ilustración. Puedes cambiarla también o dejarla como está.",
            othersText(listOf(workoutKey(1)), workoutKey(1)),
        )
    }

    /** Aplica la matriz como Android: filas RGBA por la columna del píxel. */
    private fun FloatArray.on(vararg rgba: Float) =
        FloatArray(4) { row -> (0..3).map { this[row * 5 + it] * rgba[it] }.sum() + this[row * 5 + 4] }

    @Test
    fun `sobre fondo neutro el gris se queda y la pieza toma el acento`() {
        val accent = Color(1f, 0.8f, 0.2f)
        val matrix = illustrationMatrix(accent)
        assertArrayEquals(floatArrayOf(0.4f, 0.4f, 0.4f, 1f), matrix.on(0.4f, 0.4f, 0.4f, 1f), TOLERANCE)
        assertArrayEquals(floatArrayOf(accent.red, accent.green, accent.blue, 0.5f), matrix.on(0f, 1f, 0f, 0.5f), TOLERANCE)
    }

    @Test
    fun `sobre el acento todo queda en grises`() {
        val matrix = illustrationMatrix(null)
        assertArrayEquals(floatArrayOf(0.4f, 0.4f, 0.4f, 1f), matrix.on(0.4f, 0.4f, 0.4f, 1f), TOLERANCE)
        assertArrayEquals(floatArrayOf(0.7f, 0.7f, 0.7f, 0.5f), matrix.on(0f, 0.7f, 0f, 0.5f), TOLERANCE)
    }

    @Test
    fun `el índice cuadra con el catálogo y con las imágenes`() {
        val assets = File("src/main/assets")
        val index = Illustrations.parse(File(assets, "illustrations.json").readText())
        val catalog = Json.parseToJsonElement(File(assets, "exercises.json").readText()).jsonArray
            .map { it.jsonObject.getValue("key").jsonPrimitive.content }.toSet()
        val ids = index.groups.flatMap { group -> group.items.map { it.id } }
        val images = File(assets, "illustrations").list().orEmpty().toSet()

        assertEquals("Ejercicios que no están en el catálogo", emptySet<String>(), index.exercises.keys - catalog)
        assertEquals("Ilustraciones que no están en ningún grupo", emptySet<String>(), index.exercises.values.toSet() - ids.toSet())
        assertEquals("Ids repetidos", emptyList<String>(), ids.repeated())
        // El nombre del grupo es su clave en la cuadrícula.
        assertEquals("Grupos repetidos", emptyList<String>(), index.groups.map { it.label }.repeated())
        assertEquals("Imágenes que faltan", emptyList<String>(), ids.flatMap { listOf("$it.webp", "${it}_s.webp") } - images)
    }

    private fun List<String>.repeated() = groupBy { it }.filterValues { it.size > 1 }.keys.toList()

    private companion object {
        const val TOLERANCE = 0.005f
    }
}
