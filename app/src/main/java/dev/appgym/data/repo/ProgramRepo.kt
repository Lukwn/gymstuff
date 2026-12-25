package dev.appgym.data.repo

import androidx.room.withTransaction
import dev.appgym.App
import dev.appgym.data.db.DayFull
import dev.appgym.data.db.PlanExercise
import dev.appgym.data.db.Program
import dev.appgym.data.db.ProgramDay
import dev.appgym.domain.ProgramGoal
import dev.appgym.domain.enumOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Rutina de ejemplo de assets/programs.json. */
@Serializable
data class Template(val name: String, val description: String, val goal: String, val days: List<TemplateDay>)

@Serializable
data class TemplateDay(val name: String, val note: String = "", val exercises: List<TemplateExercise>)

@Serializable
data class TemplateExercise(val key: String, val target: String, val superset: Int? = null, val note: String = "")

/** Cambios en las rutinas que tocan varias filas a la vez. */
class ProgramRepo(private val app: App) {
    private val db = app.db
    private val dao = db.programs()

    suspend fun create(name: String, description: String, goal: ProgramGoal): Long = db.withTransaction {
        dao.upsert(Program(name = name, description = description, goal = goal, position = nextPosition()))
    }

    suspend fun duplicate(programId: Long): Long? = db.withTransaction {
        val source = dao.get(programId) ?: return@withTransaction null
        val id = dao.upsert(
            source.program.copy(
                id = 0, name = "${source.program.name} (copia)", position = nextPosition(),
                createdAt = System.currentTimeMillis(), importKey = null,
            )
        )
        source.days.forEach { copyDay(it, it.day.copy(programId = id)) }
        id
    }

    suspend fun addDay(programId: Long, name: String): Long = db.withTransaction {
        dao.upsertDay(ProgramDay(programId = programId, name = name, position = nextDayPosition(programId)))
    }

    /** La copia queda al final de la misma rutina. */
    suspend fun duplicateDay(dayId: Long): Long? = db.withTransaction {
        val source = dao.getDay(dayId) ?: return@withTransaction null
        val day = source.day
        copyDay(source, day.copy(name = "${day.name} (copia)", position = nextDayPosition(day.programId)))
    }

    /** Añade ejercicios al final del día con lo que mide cada uno por defecto. */
    suspend fun addExercises(dayId: Long, exerciseIds: List<Long>) = db.withTransaction {
        var position = (dao.getDay(dayId)?.exercises?.maxOfOrNull { it.plan.position } ?: -1) + 1
        exerciseIds.forEach { id ->
            val e = db.exercises().get(id) ?: return@forEach
            dao.upsertPlan(PlanExercise(dayId = dayId, exerciseId = id, position = position++, tracks = e.tracks))
        }
    }

    /** Guarda el orden recibido y deshace las superseries que se hayan quedado sueltas. */
    suspend fun arrange(ordered: List<PlanExercise>) = dao.updatePlans(normalized(ordered))

    suspend fun remove(plan: PlanExercise) = db.withTransaction {
        dao.deletePlan(plan)
        dao.getDay(plan.dayId)?.let { day -> arrange(day.exercises.map { it.plan }) }
        Unit
    }

    suspend fun templates(): List<Template> = withContext(Dispatchers.IO) {
        val raw = app.assets.open("programs.json").bufferedReader().use { it.readText() }
        Json.decodeFromString<List<Template>>(raw)
    }

    /** Copia una plantilla como rutina propia y devuelve su id. */
    suspend fun add(template: Template): Long {
        // En el primer arranque el catálogo puede no estar volcado todavía.
        if (db.exercises().catalog().isEmpty()) app.catalog.sync()
        return db.withTransaction {
            val catalog = db.exercises().catalog().associateBy { it.catalogKey }
            val goal = enumOrNull<ProgramGoal>(template.goal) ?: ProgramGoal.GENERAL
            val programId = create(template.name, template.description, goal)
            template.days.forEachIndexed { d, day ->
                val dayId = dao.upsertDay(ProgramDay(programId = programId, name = day.name, note = day.note, position = d))
                day.exercises.forEachIndexed { i, item ->
                    val e = catalog[item.key] ?: return@forEachIndexed
                    dao.upsertPlan(
                        PlanExercise(
                            dayId = dayId, exerciseId = e.id, position = i, superset = item.superset,
                            target = item.target, note = item.note, tracks = e.tracks,
                        )
                    )
                }
            }
            programId
        }
    }

    private suspend fun copyDay(source: DayFull, target: ProgramDay): Long {
        val id = dao.upsertDay(target.copy(id = 0, importKey = null))
        source.exercises.forEach { dao.upsertPlan(it.plan.copy(id = 0, dayId = id)) }
        return id
    }

    private suspend fun nextPosition(): Int = (dao.all().first().maxOfOrNull { it.program.position } ?: -1) + 1

    private suspend fun nextDayPosition(programId: Long): Int =
        (dao.get(programId)?.days?.maxOfOrNull { it.day.position } ?: -1) + 1

    /**
     * Renumera posiciones y superseries: solo quedan los tramos contiguos de dos o más,
     * y dos tramos separados no comparten número.
     */
    private fun normalized(ordered: List<PlanExercise>): List<PlanExercise> {
        val result = ordered.mapIndexed { i, e -> e.copy(position = i) }.toMutableList()
        val used = mutableSetOf<Int>()
        var start = 0
        while (start < result.size) {
            val number = result[start].superset
            var end = start + 1
            while (number != null && end < result.size && result[end].superset == number) end++
            if (number != null) {
                val assigned = when {
                    end - start < 2 -> null
                    number !in used -> number
                    else -> (ordered.maxOf { it.superset ?: 0 }.coerceAtLeast(used.max())) + 1
                }
                assigned?.let(used::add)
                for (i in start until end) result[i] = result[i].copy(superset = assigned)
            }
            start = end
        }
        return result
    }
}
