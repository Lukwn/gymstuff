package dev.appgym

import dev.appgym.data.db.Exercise
import dev.appgym.data.repo.refreshed
import dev.appgym.domain.Muscle
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogTest {
    private fun asset(name: String) = Json.parseToJsonElement(File("src/main/assets/$name").readText())

    @Test
    fun `cada ejercicio con instrucciones las tiene en español, con los mismos pasos`() {
        fun steps(text: String) = text.split('\n').count { it.isNotBlank() }
        val english = asset("exercises.json").jsonArray.map { it.jsonObject }
            .associate { it.getValue("key").jsonPrimitive.content to it["instructions"]?.jsonPrimitive?.content.orEmpty() }
            .filterValues { it.isNotBlank() }
        val spanish = asset("instructions_es.json").jsonObject.mapValues { it.value.jsonPrimitive.content }
        assertEquals(english.mapValues { steps(it.value) }, spanish.mapValues { steps(it.value) })
    }

    @Test
    fun `al traducir se respeta lo que ha escrito el usuario`() {
        val fresh = Exercise(catalogKey = "Squat", name = "Sentadilla", muscle = Muscle.QUADRICEPS, instructions = "Baja.")
        val old = fresh.copy(id = 7, instructions = "Go down.", note = "Rack 3", isFavorite = true, unilateral = true)
        val edited = old.copy(name = "Mi sentadilla", isEdited = true)

        assertEquals(old.copy(instructions = "Baja."), refreshed(old, fresh, "Go down."))
        assertEquals(edited.copy(instructions = "Baja."), refreshed(edited, fresh, "Go down."))
        val own = edited.copy(instructions = "A mi manera.")
        assertEquals(own, refreshed(own, fresh, "Go down."))
    }
}
