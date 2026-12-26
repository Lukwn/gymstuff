package dev.appgym.ui.library

import dev.appgym.data.db.Exercise
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import java.text.Collator
import java.text.Normalizer

enum class ListScope(val label: String) { FAVORITES("Favoritos"), RECENT("Recientes"), MINE("Míos"), ARCHIVED("Archivados") }

data class Filters(
    val scope: ListScope? = null,
    val muscle: Muscle? = null,
    val equipment: Equipment? = null,
    val category: Category? = null,
)

private val marks = Regex("\\p{Mn}+")
private val spaces = Regex("\\s+")

/** Minúsculas y sin tildes, para comparar texto escrito a mano. */
private fun fold(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase()

class Indexed(val exercise: Exercise) {
    val name = fold("${exercise.name} ${exercise.nameEn.orEmpty()}")
    val text = "$name ${fold("${exercise.muscle.label} ${exercise.equipment.label}")}"
}

/** Orden alfabético español, con las tildes en su sitio. */
fun index(exercises: List<Exercise>): List<Indexed> {
    val collator = Collator.getInstance(Fmt.locale)
    return exercises.sortedWith { a, b -> collator.compare(a.name, b.name) }.map(::Indexed)
}

/** Todas las palabras de [query], en cualquier orden, en el nombre (salen antes), el músculo o el equipo. Los archivados solo salen con su filtro. */
fun search(all: List<Indexed>, recentIds: List<Long>, query: String, filters: Filters): List<Exercise> {
    val words = fold(query).split(spaces).filter { it.isNotEmpty() }
    val recent = if (filters.scope == ListScope.RECENT) recentIds.withIndex().associate { it.value to it.index } else emptyMap()
    val found = all.filter { item ->
        val e = item.exercise
        e.isArchived == (filters.scope == ListScope.ARCHIVED) &&
            when (filters.scope) {
                ListScope.FAVORITES -> e.isFavorite
                ListScope.RECENT -> e.id in recent
                ListScope.MINE -> e.isCustom
                ListScope.ARCHIVED, null -> true
            } &&
            (filters.muscle == null || e.muscle == filters.muscle) &&
            (filters.equipment == null || e.equipment == filters.equipment) &&
            (filters.category == null || e.category == filters.category) &&
            words.all { it in item.text }
    }.sortedByDescending { item -> words.all { it in item.name } }.map { it.exercise }
    return if (filters.scope == ListScope.RECENT) found.sortedBy { recent.getValue(it.id) } else found
}

/** Con texto, o acotado a una lista o a un músculo, sale todo seguido. */
fun isGrouped(query: String, filters: Filters) = query.isBlank() && filters.scope == null && filters.muscle == null

/** Los [used] primeros ejercicios ya se han usado. */
class MuscleGroup(val muscle: Muscle, val items: List<Exercise>, val used: Int) {
    fun rows(open: Set<Muscle>): Int = if (muscle in open) 1 + items.size else 1
}

/** [found] por músculo principal, sin grupos vacíos: primero lo usado hace menos y el resto en el orden que traía. */
fun groups(found: List<Exercise>, recentIds: List<Long>): List<MuscleGroup> {
    val order = recentIds.withIndex().associate { it.value to it.index }
    val byMuscle = found.groupBy { it.muscle }
    return Muscle.entries.mapNotNull { muscle ->
        byMuscle[muscle]?.let { items ->
            MuscleGroup(muscle, items.sortedBy { order[it.id] ?: Int.MAX_VALUE }, items.count { it.id in order })
        }
    }
}

/** Puesto en la lista de la cabecera de [muscle]. El 0 es de los accesos a favoritos y recientes. */
fun List<MuscleGroup>.headerIndex(muscle: Muscle, open: Set<Muscle>): Int =
    1 + takeWhile { it.muscle != muscle }.sumOf { it.rows(open) }

/** Grupo al que pertenece la fila [index]; null en los accesos. */
fun List<MuscleGroup>.groupAt(index: Int, open: Set<Muscle>): Muscle? {
    if (index < 1) return null
    var end = 1
    return firstOrNull { end += it.rows(open); index < end }?.muscle
}
