package dev.appgym.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class IllustrationItem(val id: String, val label: String)

@Serializable
data class IllustrationGroup(val label: String, val items: List<IllustrationItem>)

/** Ilustraciones incluidas ([groups]), la de cada ejercicio del catálogo ([exercises]) y lo que ha elegido el usuario ([picks]). */
@Serializable
data class Illustrations(
    val groups: List<IllustrationGroup> = emptyList(),
    /** Clave del catálogo → id. */
    val exercises: Map<String, String> = emptyMap(),
    /** [exerciseKey], [planKey] o [workoutKey] → id o [NONE]. */
    val picks: Map<String, String> = emptyMap(),
    /** Las capas para dibujar los discos (assets/plates.json). */
    val plates: PlateIndex = PlateIndex(),
) {
    private val labels by lazy { groups.flatMap { g -> g.items.map { it.id to "${g.label} · ${it.label}" } }.toMap() }

    /** Elección guardada en [key], que puede ser [NONE]; null si no hay o si esa ilustración ya no existe. */
    fun picked(key: String): String? = picks[key]?.takeIf { it == NONE || it in labels }

    /** Manda la entrada del día o del entreno ([entry]), luego el ejercicio y luego el catálogo. null = muñeco de músculos. */
    fun resolve(exerciseId: Long, catalogKey: String?, entry: String? = null): String? {
        val id = entry?.let(::picked) ?: picked(exerciseKey(exerciseId)) ?: exercises[catalogKey]
        return id?.takeIf { it in labels }
    }

    /** De [entries], las que seguirían viéndose distintas si el ejercicio pasara a enseñar [shown] (null = muñeco). */
    fun overriding(entries: Collection<String>, shown: String?): List<String> =
        entries.filter { key -> picked(key)?.let { it != (shown ?: NONE) } == true }

    /** Con su grupo: hay varias «Barra recta». */
    fun label(id: String): String? = labels[id]

    companion object {
        /** El usuario prefiere el muñeco de músculos. */
        const val NONE = "none"

        private val json = Json { ignoreUnknownKeys = true }

        /** Lee el índice de assets/illustrations.json. */
        fun parse(raw: String): Illustrations = json.decodeFromString(raw)
    }
}

/** Elecciones tras guardar [id] en [key] (null la quita) y quitar las de [clear]. */
fun Map<String, String>.choosing(key: String, id: String?, clear: Collection<String> = emptyList()): Map<String, String> =
    (this - clear.toSet()).let { if (id == null) it - key else it + (key to id) }

fun exerciseKey(id: Long) = "e$id"
fun planKey(id: Long) = "p$id"
fun workoutKey(id: Long) = "w$id"
