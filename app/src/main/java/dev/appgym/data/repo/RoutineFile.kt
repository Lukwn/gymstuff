package dev.appgym.data.repo

import dev.appgym.data.db.ProgramFull
import dev.appgym.data.db.Rests
import dev.appgym.data.db.Tracks
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** Rutina en JSON: las de ejemplo de assets/programs.json y las del fichero de rutina. */
@Serializable
data class Template(
    val name: String,
    val description: String = "",
    val goal: String = "GENERAL",
    val days: List<TemplateDay>,
)

@Serializable
data class TemplateDay(val name: String, val note: String = "", val exercises: List<TemplateExercise> = emptyList())

/** [alias], [muscle], [secondary], [equipment] y [unilateral] solo hacen falta para crear los ejercicios que no son del catálogo. */
@Serializable
data class TemplateExercise(
    val key: String? = null,
    val name: String = "",
    val alias: String = "",
    val muscle: String? = null,
    val secondary: List<String> = emptyList(),
    val equipment: String? = null,
    val target: String = "",
    val superset: Int? = null,
    val note: String = "",
    val tracks: Tracks? = null,
    val rests: Rests? = null,
    val unilateral: Boolean = false,
)

/** Lectura y escritura del fichero de rutina (docs/ARQUITECTURA.md). */
object RoutineFile {
    private const val FORMAT = "gymstuff-rutina"
    private const val VERSION = 1
    private const val NOT_A_ROUTINE = "El fichero no es una rutina de gymstuff."

    @OptIn(ExperimentalSerializationApi::class)
    @Serializable
    private class Document(
        @EncodeDefault val format: String = FORMAT,
        @EncodeDefault val version: Int = VERSION,
        val routines: List<Template> = emptyList(),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun encode(routines: List<Template>): String = json.encodeToString(Document(routines = routines))

    fun decode(text: String): List<Template> {
        val routines = try {
            val root = json.parseToJsonElement(text.removePrefix("\uFEFF")).jsonObject
            // La versión se mira antes que el resto: una futura puede tener otra forma.
            val format = (root["format"] as? JsonPrimitive)?.contentOrNull
            val version = (root["version"] as? JsonPrimitive)?.intOrNull
            if (format != FORMAT || version == null) throw UserError(NOT_A_ROUTINE)
            if (version > VERSION) throw UserError("Esta rutina es de una versión más nueva de gymstuff. Actualiza la app.")
            json.decodeFromJsonElement<Document>(root).routines
        } catch (e: IllegalArgumentException) {
            // SerializationException incluida.
            throw UserError(NOT_A_ROUTINE, e)
        }
        if (routines.isEmpty()) throw UserError("El fichero no contiene ninguna rutina.")
        return routines
    }
}

fun ProgramFull.toTemplate() = Template(
    name = program.name,
    description = program.description,
    goal = program.goal.name,
    days = days.map { day ->
        TemplateDay(
            name = day.day.name,
            note = day.day.note,
            exercises = day.exercises.map { (plan, exercise) ->
                val custom = exercise.catalogKey == null
                TemplateExercise(
                    key = exercise.catalogKey,
                    name = exercise.name,
                    alias = if (custom) exercise.alias else "",
                    muscle = exercise.muscle.name.takeIf { custom },
                    secondary = if (custom) exercise.secondary.map { it.name } else emptyList(),
                    equipment = exercise.equipment.name.takeIf { custom },
                    target = plan.target,
                    superset = plan.superset,
                    note = plan.note,
                    tracks = plan.tracks,
                    rests = plan.rests.takeIf { it != Rests() },
                    unilateral = custom && exercise.unilateral,
                )
            },
        )
    },
)
