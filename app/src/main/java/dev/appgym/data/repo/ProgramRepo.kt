package dev.appgym.data.repo

import android.net.Uri
import androidx.room.withTransaction
import dev.appgym.App
import dev.appgym.data.db.DayFull
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.PlanExercise
import dev.appgym.data.db.Program
import dev.appgym.data.db.ProgramDay
import dev.appgym.data.db.Rests
import dev.appgym.data.db.Tracks
import dev.appgym.domain.Equipment
import dev.appgym.domain.GymUpIdentity
import dev.appgym.domain.Muscle
import dev.appgym.domain.ProgramGoal
import dev.appgym.domain.enumOrNull
import dev.appgym.domain.planKey
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Resultado de importar un fichero: nombres de los ejercicios creados y de los que no se han podido añadir. */
data class ImportedRoutines(val ids: List<Long>, val created: List<String>, val skipped: List<String>)

/** Cambios en las rutinas que tocan varias filas a la vez. */
class ProgramRepo(private val app: App) {
    private val db = app.db
    private val dao = db.programs()

    suspend fun create(name: String, description: String, goal: ProgramGoal): Long = db.withTransaction {
        dao.upsert(Program(name = name, description = description, goal = goal, position = nextPosition()))
    }

    suspend fun duplicate(programId: Long): Long? = inheriting { inherited ->
        val source = dao.get(programId) ?: return@inheriting null
        val id = dao.upsert(
            source.program.copy(
                id = 0, name = "${source.program.name} (copia)", position = nextPosition(),
                createdAt = System.currentTimeMillis(), importKey = null,
            )
        )
        source.days.forEach { copyDay(it, it.day.copy(programId = id), inherited) }
        id
    }

    suspend fun addDay(programId: Long, name: String): Long = db.withTransaction {
        dao.upsertDay(ProgramDay(programId = programId, name = name, position = nextDayPosition(programId)))
    }

    /** La copia queda al final de la misma rutina. */
    suspend fun duplicateDay(dayId: Long): Long? = inheriting { inherited ->
        val source = dao.getDay(dayId) ?: return@inheriting null
        val day = source.day
        copyDay(source, day.copy(name = "${day.name} (copia)", position = nextDayPosition(day.programId)), inherited)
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
        ensureCatalog()
        return db.withTransaction {
            val catalog = db.exercises().catalog().associateBy { it.catalogKey }
            insert(template, nextPosition()) { item -> item.key?.let { catalog[it] } }
        }
    }

    /** Crea las rutinas de un fichero, todas o ninguna. */
    suspend fun import(uri: Uri): ImportedRoutines = withContext(Dispatchers.IO) {
        val routines = RoutineFile.decode(read(uri))
        ensureCatalog()
        val index = ExerciseIndex(db.exercises().all().first())
        val created = mutableListOf<String>()
        val skipped = linkedSetOf<String>()
        val ids = db.withTransaction {
            val first = nextPosition()
            routines.mapIndexed { i, routine ->
                insert(routine, first + i) { item ->
                    index.find(item) ?: newExercise(item)?.also {
                        index.add(it)
                        created.add(it.name)
                    } ?: run {
                        skipped.add(item.name.ifBlank { item.key.orEmpty() }.ifBlank { "ejercicio sin nombre" })
                        null
                    }
                }
            }
        }
        ImportedRoutines(ids, created, skipped.toList())
    }

    /** Fichero para compartir la rutina; null si ya no existe. */
    suspend fun export(programId: Long): File? {
        val full = dao.get(programId) ?: return null
        return withContext(Dispatchers.IO) {
            val slug = GymUpIdentity.normalize(full.program.name)
                .replace(Regex("[^\\p{L}\\p{N}]+"), "-")
                .trim('-').take(40).trim('-')
                .ifEmpty { "rutina" }
            File(BackupRepo.shareDirectory(app), "gymstuff-rutina-$slug.json")
                .apply { writeText(RoutineFile.encode(listOf(full.toTemplate()))) }
        }
    }

    /** En el primer arranque el catálogo puede no estar volcado todavía. */
    private suspend fun ensureCatalog() {
        if (db.exercises().catalog().isEmpty()) app.catalog.sync()
    }

    private fun read(uri: Uri): String {
        val unreadable = "No se puede leer ese fichero."
        return try {
            val input = app.contentResolver.openInputStream(uri) ?: throw UserError(unreadable)
            val bytes = ByteArrayOutputStream()
            input.use { it.copyLimited(bytes, MAX_FILE_BYTES) }
            bytes.toString("UTF-8")
        } catch (e: IOException) {
            throw UserError(unreadable, e)
        } catch (e: SecurityException) {
            throw UserError(unreadable, e)
        }
    }

    /** Guarda la rutina; [resolve] da el ejercicio de cada entrada, o null para omitirla. Va dentro de una transacción. */
    private suspend fun insert(template: Template, position: Int, resolve: suspend (TemplateExercise) -> Exercise?): Long {
        val goal = enumOrNull<ProgramGoal>(template.goal) ?: ProgramGoal.GENERAL
        val name = template.name.ifBlank { "Rutina importada" }
        val programId = dao.upsert(Program(name = name, description = template.description, goal = goal, position = position))
        template.days.forEachIndexed { d, day ->
            val dayName = day.name.ifBlank { "Día ${d + 1}" }
            val dayId = dao.upsertDay(ProgramDay(programId = programId, name = dayName, note = day.note, position = d))
            val plans = day.exercises.mapNotNull { item ->
                val e = resolve(item) ?: return@mapNotNull null
                PlanExercise(
                    dayId = dayId, exerciseId = e.id, superset = item.superset, target = item.target, note = item.note,
                    tracks = item.tracks ?: e.tracks, rests = valid(item.rests),
                )
            }
            normalized(plans).forEach { dao.upsertPlan(it) }
        }
        return programId
    }

    private fun valid(rests: Rests?): Rests {
        fun Int?.inRange() = this?.takeIf { it in 1..3600 }
        return Rests(
            rests?.work.inRange(), rests?.warmup.inRange(), rests?.afterExercise.inRange(),
            rests?.sides?.takeIf { it in 0..3600 },
        )
    }

    /** Ejercicio propio para una entrada sin equivalente; null si le faltan el nombre o el músculo. */
    private suspend fun newExercise(item: TemplateExercise): Exercise? {
        val name = item.name.trim().ifEmpty { return null }
        val muscle = enumOrNull<Muscle>(item.muscle) ?: return null
        val exercise = Exercise(
            name = name,
            alias = item.alias.trim(),
            muscle = muscle,
            secondary = item.secondary.mapNotNull { enumOrNull<Muscle>(it) }.distinct() - muscle,
            equipment = enumOrNull<Equipment>(item.equipment) ?: Equipment.OTHER,
            tracks = item.tracks ?: Tracks(),
            unilateral = item.unilateral,
        )
        return exercise.copy(id = db.exercises().insert(exercise))
    }

    /** Busca por clave del catálogo y, si no, por nombre; a igualdad, los no archivados y luego los propios. */
    private class ExerciseIndex(exercises: List<Exercise>) {
        private val byKey = mutableMapOf<String, Exercise>()
        private val byName = mutableMapOf<String, Exercise>()
        private val byNameEn = mutableMapOf<String, Exercise>()

        init {
            exercises.sortedWith(compareBy({ it.isArchived }, { !it.isCustom })).forEach(::add)
        }

        fun add(e: Exercise) {
            e.catalogKey?.let { byKey[it] = e }
            byName.putIfAbsent(GymUpIdentity.normalize(e.name), e)
            e.nameEn?.let { byNameEn.putIfAbsent(GymUpIdentity.normalize(it), e) }
        }

        fun find(item: TemplateExercise): Exercise? {
            item.key?.let { byKey[it] }?.let { return it }
            val name = GymUpIdentity.normalize(item.name).ifEmpty { return null }
            return byName[name] ?: byNameEn[name]
        }
    }

    /** Transacción que copia días; al acabar, las copias heredan las ilustraciones apuntadas en la lista. */
    private suspend fun inheriting(copy: suspend (MutableList<Pair<String, String>>) -> Long?): Long? {
        val inherited = mutableListOf<Pair<String, String>>()
        val id = db.withTransaction { copy(inherited) }
        app.illustrations.copy(inherited)
        return id
    }

    private suspend fun copyDay(source: DayFull, target: ProgramDay, inherited: MutableList<Pair<String, String>>): Long {
        val id = dao.upsertDay(target.copy(id = 0, importKey = null))
        source.exercises.forEach { (plan) ->
            inherited += planKey(plan.id) to planKey(dao.upsertPlan(plan.copy(id = 0, dayId = id)))
        }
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

    private companion object {
        const val MAX_FILE_BYTES = 1L * 1024 * 1024
    }
}
