package dev.appgym.domain

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Reconoce las filas ya importadas de GymUp. Sus `_id` se repiten entre historiales distintos, así que las claves
 * llevan además contenido de origen, para que editar la fila aquí no rompa el reconocimiento. Las claves antiguas
 * ("gymup:<tipo>:<id>") no lo llevan y se comparan con los valores actuales de la fila. Ante la duda se duplica:
 * perder datos no se ve.
 */
object GymUpIdentity {
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    fun trainingKey(id: Long, start: Long) = "gymup:training:$id:$start"
    fun programKey(id: Long, addingTime: Long?) = "gymup:program:$id:${addingTime ?: 0}"
    fun dayKey(id: Long, programAddingTime: Long?, programId: Long) = "gymup:day:$id:${programAddingTime ?: 0}:$programId"
    fun exerciseKey(id: Long, name: String) = "gymup:exercise:$id:${normalize(name)}"

    /** Ejercicio de fábrica sin equivalente en el catálogo: su id significa lo mismo en todas las copias. */
    fun factoryKey(id: Long) = "gymup:exercise:$id"
    fun measureKey(id: Long, type: MeasureType, date: Long) = "gymup:bparam:$id:${type.name}:$date"
    fun noteKey(id: Long, addingTime: Long?) = "gymup:note:$id:${addingTime ?: 0}"

    /** El índice de importKey es único: a una clave ya usada se le añade un número, que al leerla se ignora. */
    fun unique(key: String, used: MutableSet<String>): String {
        var candidate = key
        var n = 2
        while (!used.add(candidate)) candidate = "$key:${n++}"
        return candidate
    }

    /** Minúsculas, sin tildes y con los espacios colapsados. */
    fun normalize(name: String): String = Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(MARKS, "")
        .replace(SPACES, " ")
        .trim()

    private val MARKS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")

    /** Trozos de una clave de ese tipo; null si no lo es. El id de GymUp es el tercero. */
    private fun parts(key: String?, type: String, limit: Int = 0): List<String>? =
        key?.split(':', limit = limit)?.takeIf { it.size >= 3 && it[0] == "gymup" && it[1] == type && it[2].toLongOrNull() != null }

    /**
     * Empareja lo entrante de un fichero con lo que ya había. Cada regla se resuelve para todo el fichero antes de
     * pasar a la siguiente y cada fila conocida se usa como mucho una vez.
     */
    private fun <S, K> pair(incoming: List<S>, vararg rules: (S) -> List<K>): List<K?> {
        val result = MutableList<K?>(incoming.size) { null }
        val claimed = HashSet<K>()
        rules.forEach { rule ->
            incoming.forEachIndexed { index, source ->
                if (result[index] == null) {
                    result[index] = rule(source).firstOrNull { it !in claimed }?.also { claimed.add(it) }
                }
            }
        }
        return result
    }

    // --- Entrenos ---

    data class Training(val id: Long, val start: Long, val name: String, val planned: Boolean)

    data class KnownTraining(val rowId: Long, val id: Long, val start: Long, val name: String, val planned: Boolean)

    fun knownTraining(key: String?, rowId: Long, startedAt: Long, name: String, planned: Boolean): KnownTraining? {
        val parts = parts(key, "training") ?: return null
        return KnownTraining(rowId, parts[2].toLong(), parts.getOrNull(3)?.toLongOrNull() ?: startedAt, name, planned)
    }

    fun matchTrainings(incoming: List<Training>, known: List<KnownTraining>): List<KnownTraining?> {
        val byId = known.groupBy { it.id }
        val byStart = known.groupBy { it.start to it.name }
        return pair(
            incoming,
            { t -> byId[t.id].orEmpty().filter { it.start == t.start } },
            { t -> byId[t.id].orEmpty().filter { abs(it.start - t.start) < DAY_MS }.sortedBy { abs(it.start - t.start) } },
            { t -> byId[t.id].orEmpty().filter { it.name == t.name && (it.planned || t.planned) } },
            { t -> byStart[t.start to t.name].orEmpty().filter { it.id != t.id } },
        )
    }

    // --- Rutinas y días ---

    data class Program(val id: Long, val addingTime: Long?, val name: String)

    /** [addingTime] es el de la clave; en las antiguas, la fecha de creación de la fila. */
    data class KnownProgram(val rowId: Long, val id: Long, val addingTime: Long?, val name: String, val legacy: Boolean)

    fun knownProgram(key: String?, rowId: Long, createdAt: Long, name: String): KnownProgram? {
        val parts = parts(key, "program") ?: return null
        val legacy = parts.size == 3
        val addingTime = if (legacy) createdAt else parts[3].toLongOrNull()
        return KnownProgram(rowId, parts[2].toLong(), addingTime?.takeIf { it > 0 }, name, legacy)
    }

    fun matchPrograms(incoming: List<Program>, known: List<KnownProgram>): List<KnownProgram?> {
        val byId = known.groupBy { it.id }
        val byAdding = known.groupBy { it.addingTime to it.name }
        return pair(
            incoming,
            { p ->
                byId[p.id].orEmpty().filter {
                    if (p.addingTime != null) it.addingTime == p.addingTime
                    else it.name == p.name && (it.legacy || it.addingTime == null)
                }
            },
            { p -> if (p.addingTime == null) emptyList() else byAdding[p.addingTime to p.name].orEmpty().filter { it.id != p.id } },
        )
    }

    data class KnownDay(val rowId: Long, val programId: Long, val id: Long)

    fun knownDay(key: String?, rowId: Long, programId: Long): KnownDay? {
        val parts = parts(key, "day") ?: return null
        return KnownDay(rowId, programId, parts[2].toLong())
    }

    /** Días de una rutina entrante contra los de la rutina nuestra [programId]. */
    fun matchDays(ids: List<Long>, programId: Long, known: List<KnownDay>): List<KnownDay?> {
        val byId = known.filter { it.programId == programId }.groupBy { it.id }
        return pair(ids, { id -> byId[id].orEmpty() })
    }

    // --- Ejercicios propios ---

    data class CustomExercise(val id: Long, val name: String)

    /** [name] ya normalizado. */
    data class KnownExercise(val rowId: Long, val id: Long, val name: String)

    /** Solo para filas propias (sin gymupId): las de fábrica comparten la forma de la clave antigua. */
    fun knownExercise(key: String?, rowId: Long, currentName: String): KnownExercise? {
        // El nombre va al final y puede contener ":".
        val parts = parts(key, "exercise", limit = 4) ?: return null
        return KnownExercise(rowId, parts[2].toLong(), parts.getOrNull(3) ?: normalize(currentName))
    }

    /**
     * Ejercicio propio sin clave (creado a mano o por una rutina importada): solo se reconoce por nombre. Debe ir
     * detrás de los que tienen clave.
     */
    fun unkeyedExercise(rowId: Long, name: String) = KnownExercise(rowId, 0, normalize(name))

    fun matchExercises(incoming: List<CustomExercise>, known: List<KnownExercise>): List<KnownExercise?> {
        val byName = known.groupBy { it.name }
        return pair(
            incoming,
            { e -> byName[normalize(e.name)].orEmpty().filter { it.id == e.id } },
            { e -> byName[normalize(e.name)].orEmpty() },
        )
    }

    // --- Medidas ---

    data class Measure(val id: Long, val type: MeasureType, val date: Long, val value: Double)

    data class KnownMeasure(val rowId: Long, val id: Long, val type: MeasureType, val date: Long, val value: Double)

    fun knownMeasure(key: String?, rowId: Long, type: MeasureType, date: Long, value: Double): KnownMeasure? {
        val parts = parts(key, "bparam") ?: return null
        return KnownMeasure(
            rowId,
            parts[2].toLong(),
            enumOrNull<MeasureType>(parts.getOrNull(3)) ?: type,
            parts.getOrNull(4)?.toLongOrNull() ?: date,
            value,
        )
    }

    fun matchMeasures(incoming: List<Measure>, known: List<KnownMeasure>): List<KnownMeasure?> {
        val byDate = known.groupBy { it.type to it.date }
        return pair(
            incoming,
            { m -> byDate[m.type to m.date].orEmpty().filter { it.id == m.id } },
            { m -> byDate[m.type to m.date].orEmpty().filter { it.id != m.id && it.value == m.value } },
        )
    }

    // --- Notas ---

    data class Note(val id: Long, val addingTime: Long?, val title: String, val text: String)

    /** [addingTime] es el de la clave; en las antiguas, la última modificación de la fila. */
    data class KnownNote(
        val rowId: Long,
        val id: Long,
        val addingTime: Long?,
        val title: String,
        val text: String,
        val legacy: Boolean,
    )

    fun knownNote(key: String?, rowId: Long, updatedAt: Long, title: String, text: String): KnownNote? {
        val parts = parts(key, "note") ?: return null
        val legacy = parts.size == 3
        val addingTime = if (legacy) updatedAt else parts[3].toLongOrNull()
        return KnownNote(rowId, parts[2].toLong(), addingTime?.takeIf { it > 0 }, title, text, legacy)
    }

    fun matchNotes(incoming: List<Note>, known: List<KnownNote>): List<KnownNote?> {
        val byId = known.groupBy { it.id }
        val byText = known.groupBy { it.title to it.text }
        return pair(
            incoming,
            { n ->
                byId[n.id].orEmpty().filter {
                    val sameText = it.title == n.title && it.text == n.text
                    if (n.addingTime != null) it.addingTime == n.addingTime || (it.legacy && sameText)
                    else sameText && (it.legacy || it.addingTime == null)
                }
            },
            { n ->
                if (n.addingTime == null) emptyList()
                else byText[n.title to n.text].orEmpty().filter { it.id != n.id && it.addingTime == n.addingTime }
            },
        )
    }
}
