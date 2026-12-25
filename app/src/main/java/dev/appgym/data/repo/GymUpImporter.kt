package dev.appgym.data.repo

import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import dev.appgym.App
import dev.appgym.data.db.BodyMeasure
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Goal
import dev.appgym.data.db.Note
import dev.appgym.data.db.PlanExercise
import dev.appgym.data.db.Program
import dev.appgym.data.db.ProgramDay
import dev.appgym.data.db.Rests
import dev.appgym.data.db.Tracks
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.GoalType
import dev.appgym.domain.GymUpMapping
import dev.appgym.domain.MeasureType
import dev.appgym.domain.Muscle
import dev.appgym.domain.ProgramGoal
import dev.appgym.domain.WorkoutStatus
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class ImportSummary(
    val programs: Int,
    val workouts: Int,
    val sets: Int,
    val measures: Int,
    val notes: Int,
    val goals: Int,
    val newExercises: Int,
    /** Ya importados antes: no se han duplicado. */
    val existing: Int,
    val skipped: Int,
    val reasons: List<String>,
)

/**
 * Importa la copia de la app GymUp (una base SQLite). El fichero no es de fiar: se lee entero de una copia temporal,
 * tolerando tablas, columnas y valores ausentes, y se escribe en una sola transacción.
 */
class GymUpImporter(private val app: App) {
    suspend fun import(uri: Uri): ImportSummary = withContext(Dispatchers.IO) {
        val temp = File.createTempFile("gymup", ".db", app.cacheDir)
        try {
            val input = app.contentResolver.openInputStream(uri) ?: throw UserError("No se puede leer ese fichero.")
            input.use { source -> temp.outputStream().use { source.copyLimited(it, MAX_BYTES) } }
            if (!hasSqliteHeader(temp)) throw UserError("El fichero no es una copia de GymUp.")
            val data = read(temp)
            app.catalog.sync()
            Import(data).run()
        } finally {
            temp.delete()
            File(temp.path + "-journal").delete()
        }
    }

    private fun read(file: File): Map<String, List<Row>> = try {
        // El gestor por defecto borra los ficheros dañados; el temporal ya se borra al terminar.
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY, DatabaseErrorHandler { }).use { db ->
            val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0)) }
            }
            if ("training" !in tables && "program" !in tables) throw UserError("El fichero no es una copia de GymUp.")
            COLUMNS.mapValues { (table, wanted) -> if (table in tables) db.rows(table, wanted) else emptyList() }
        }
    } catch (e: UserError) {
        throw e
    } catch (e: Exception) {
        throw UserError("La copia de GymUp está dañada o no se puede leer.", e)
    }

    /** Solo las columnas que se usan y existen: el resto puede contener imágenes enormes. */
    private fun SQLiteDatabase.rows(table: String, wanted: List<String>): List<Row> {
        val present = rawQuery("PRAGMA table_info($table)", null).use { c ->
            val name = c.getColumnIndex("name")
            buildSet { while (c.moveToNext()) add(c.getString(name)) }
        }
        val columns = wanted.filter { it in present }
        if (columns.isEmpty()) return emptyList()
        return rawQuery("SELECT ${columns.joinToString { "\"$it\"" }} FROM $table LIMIT $MAX_ROWS", null).use { c ->
            buildList {
                while (c.moveToNext()) add(Row(columns.indices.associate { columns[it] to c.value(it) }))
            }
        }
    }

    private fun Cursor.value(index: Int): Any? = when (getType(index)) {
        Cursor.FIELD_TYPE_INTEGER -> getLong(index)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(index)
        Cursor.FIELD_TYPE_STRING -> getString(index)?.take(MAX_TEXT)
        else -> null
    }

    private class Row(private val values: Map<String, Any?>) {
        fun long(column: String): Long? = when (val v = values[column]) {
            is Long -> v
            is Double -> v.toLong()
            is String -> v.trim().toLongOrNull()
            else -> null
        }

        fun int(column: String): Int? = long(column)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

        fun double(column: String): Double? = when (val v = values[column]) {
            is Long -> v.toDouble()
            is Double -> v
            is String -> v.trim().toDoubleOrNull()
            else -> null
        }?.takeIf { it.isFinite() }

        fun text(column: String): String? = values[column]?.toString()?.trim()?.ifEmpty { null }

        fun flag(column: String): Boolean = long(column) == 1L

        val id: Long get() = long("_id") ?: 0
    }

    /** Una importación: estado de lo que ya había y contadores. */
    private inner class Import(private val data: Map<String, List<Row>>) {
        private val db = app.db
        private var programs = 0
        private var workouts = 0
        private var sets = 0
        private var measures = 0
        private var notes = 0
        private var goals = 0
        private var newExercises = 0
        private var existing = 0
        private val skipped = linkedMapOf<String, Int>()

        private val thExercises = rows("th_exercise").associateBy { it.id }
        private val exerciseIds = mutableMapOf<Long, Long>()
        private val exercises = mutableMapOf<Long, Exercise>()
        private val byGymupId = mutableMapOf<Int, Exercise>()
        private val byCatalogKey = mutableMapOf<String, Exercise>()
        private val byImportKey = mutableMapOf<String, Exercise>()

        /** importKey del día → (rutina, día) en nuestra base. */
        private val days = mutableMapOf<String, Pair<Long, Long>>()

        private fun rows(table: String): List<Row> = data[table].orEmpty()

        private fun skip(reason: String, count: Int = 1) {
            skipped.merge(reason, count, Int::plus)
        }

        suspend fun run(): ImportSummary {
            // Las consultas observables se leen antes de abrir la transacción.
            val oldExercises = db.exercises().all().first()
            val oldPrograms = db.programs().all().first()
            val oldWorkouts = db.workouts().headers().first()
            val oldMeasures = db.body().measures().first()
            val oldNotes = db.body().notes().first()
            val oldGoals = db.body().goals().first()

            oldExercises.forEach { index(it) }
            db.withTransaction {
                importUserExercises()
                importPrograms(
                    programIds = oldPrograms.mapNotNull { p -> p.program.importKey?.let { it to p.program.id } }.toMap(),
                    dayIds = oldPrograms.flatMap { p ->
                        p.unsorted.mapNotNull { d -> d.day.importKey?.let { it to (p.program.id to d.day.id) } }
                    }.toMap(),
                )
                importWorkouts(oldWorkouts.mapNotNull { it.importKey }.toSet())
                importMeasures(oldMeasures.mapNotNull { it.importKey }.toSet())
                importNotes(oldNotes.mapNotNull { it.importKey }.toSet())
                importGoals(oldGoals)
            }
            return ImportSummary(
                programs, workouts, sets, measures, notes, goals, newExercises, existing,
                skipped.values.sum(), skipped.map { (reason, n) -> "$reason: $n" },
            )
        }

        private fun index(e: Exercise) {
            exercises[e.id] = e
            e.importKey?.let { byImportKey[it] = e }
            val gymupId = e.gymupId ?: return
            if (e.catalogKey != null) byGymupId.putIfAbsent(gymupId, e)
        }

        private suspend fun importUserExercises() {
            db.exercises().catalog().forEach { e -> e.catalogKey?.let { byCatalogKey[it] = e } }
            thExercises.values.forEach { row ->
                if (row.flag("isAddedByUser")) {
                    if ("gymup:exercise:${row.id}" in byImportKey) existing++
                    exerciseId(row.id)
                } else if (row.flag("isFavorite") || row.text("userComment") != null) {
                    // Favoritos y notas sobre ejercicios del catálogo, sin pisar lo que ya haya.
                    val current = byGymupId[row.id.toInt()] ?: return@forEach
                    val changed = current.copy(
                        isFavorite = current.isFavorite || row.flag("isFavorite"),
                        note = current.note.ifBlank { row.text("userComment").orEmpty() },
                    )
                    if (changed != current) db.exercises().update(changed)
                }
            }
        }

        /** Nuestro ejercicio para un th_exercise_id; lo crea si hace falta. */
        private suspend fun exerciseId(thId: Long?): Long? {
            if (thId == null || thId <= 0 || thId > Int.MAX_VALUE) return null
            exerciseIds[thId]?.let { return it }
            val row = thExercises[thId]
            val custom = row?.flag("isAddedByUser") == true
            val factoryId = thId.toInt()
            val importKey = "gymup:exercise:$thId"
            val found = byImportKey[importKey]
                ?: if (custom) null else byGymupId[factoryId] ?: GymUpMapping.catalogKeys[factoryId]?.let { byCatalogKey[it] }
            val id = found?.id ?: row?.let { create(it, importKey, custom) } ?: return null
            exerciseIds[thId] = id
            return id
        }

        private suspend fun create(row: Row, importKey: String, custom: Boolean): Long {
            val muscle = GymUpMapping.muscle(row.int("mainMuscleWorked")) ?: Muscle.ABDOMINALS
            val equipment = GymUpMapping.equipment(row.int("equipment"))
            val category = GymUpMapping.category(row.int("type"))
            val name = row.text("name").takeIf { custom } ?: GymUpMapping.exerciseName(row.id.toInt(), muscle)
            val exercise = Exercise(
                name = name,
                muscle = muscle,
                secondary = GymUpMapping.muscles(row.text("otherMuscles")) - muscle,
                equipment = equipment,
                category = category,
                mechanic = GymUpMapping.mechanic(row.int("mechanicsType")),
                force = GymUpMapping.force(row.int("force")),
                level = GymUpMapping.level(row.int("level")),
                tracks = when {
                    category == Category.CARDIO -> Tracks(weight = false, reps = false, time = true, distance = true)
                    category == Category.STRETCHING -> Tracks(weight = false, reps = false, time = true)
                    equipment == Equipment.BODY_ONLY -> Tracks(weight = false)
                    else -> Tracks()
                },
                isFavorite = row.flag("isFavorite"),
                note = row.text("userComment").orEmpty(),
                gymupId = row.id.toInt().takeUnless { custom },
                importKey = importKey,
            )
            val id = db.exercises().insert(exercise)
            index(exercise.copy(id = id))
            newExercises++
            return id
        }

        private fun tracks(row: Row, exerciseId: Long): Tracks {
            val tracks = Tracks(
                weight = row.flag("isMeasureWeight"),
                reps = row.flag("isMeasureReps"),
                time = row.flag("isMeasureTime"),
                distance = row.flag("isMeasureDistance"),
            )
            return if (tracks != Tracks(false, false, false, false)) tracks else exercises[exerciseId]?.tracks ?: Tracks()
        }

        private fun rests(row: Row) = Rests(
            work = GymUpMapping.rest(row.long("restTime")),
            warmup = GymUpMapping.rest(row.long("restTimeAfterWarming")),
            afterExercise = GymUpMapping.rest(row.long("restTimeAfterExercise")),
        )

        private fun flatten(rows: List<Row>) = GymUpMapping.flatten(
            rows,
            id = { it.id },
            parentId = { it.long("parent_id") },
            isHeader = { it.flag("hasChild") },
            order = { it.long("order_num") ?: 0 },
        )

        private suspend fun importPrograms(programIds: Map<String, Long>, dayIds: Map<String, Pair<Long, Long>>) {
            days.putAll(dayIds)
            val sourceDays = rows("day").groupBy { it.long("program_id") }
            val sourcePlans = rows("exercise").groupBy { it.long("day_id") }
            var position = db.programs().count()
            // El resto de programas son las plantillas que trae GymUp de fábrica.
            rows("program").filter { it.long("addingTime") != null || it.flag("isAddedByUser") }.forEach { program ->
                val key = "gymup:program:${program.id}"
                val known = programIds[key]
                if (known != null) existing++
                val programId = known ?: db.programs().upsert(
                    Program(
                        name = program.text("name") ?: "Rutina importada",
                        description = comments(program),
                        goal = ProgramGoal.GENERAL,
                        position = position++,
                        createdAt = program.long("addingTime") ?: System.currentTimeMillis(),
                        importKey = key,
                    )
                ).also { programs++ }

                sourceDays[program.id].orEmpty().sortedBy { it.long("order_num") ?: 0 }.forEachIndexed { index, day ->
                    val dayKey = "gymup:day:${day.id}"
                    if (dayKey in days) return@forEachIndexed
                    val dayId = db.programs().upsertDay(
                        ProgramDay(
                            programId = programId,
                            name = day.text("name") ?: "Día ${index + 1}",
                            note = comments(day),
                            position = index,
                            importKey = dayKey,
                        )
                    )
                    days[dayKey] = programId to dayId
                    importPlan(dayId, sourcePlans[day.id].orEmpty())
                }
            }
        }

        private suspend fun importPlan(dayId: Long, plan: List<Row>) {
            var position = 0
            flatten(plan).forEach { (row, superset) ->
                val exerciseId = exerciseId(row.long("th_exercise_id"))
                    ?: return@forEach skip("Ejercicios de rutina sin ejercicio reconocible")
                db.programs().upsertPlan(
                    PlanExercise(
                        dayId = dayId,
                        exerciseId = exerciseId,
                        position = position++,
                        superset = superset,
                        target = row.text("rule").orEmpty(),
                        tracks = tracks(row, exerciseId),
                        rests = rests(row),
                    )
                )
            }
        }

        private fun comments(row: Row): String =
            listOfNotNull(row.text("comment"), row.text("userComment")).distinct().joinToString("\n\n")

        private suspend fun importWorkouts(known: Set<String>) {
            val entries = rows("workout").groupBy { it.long("training_id") }
            val setsByEntry = rows("set_").groupBy { it.long("workout_id") }
            val now = System.currentTimeMillis()
            rows("training").forEach { training ->
                val key = "gymup:training:${training.id}"
                if (key in known) {
                    existing++
                    return@forEach
                }
                val start = training.long("startDateTime")?.takeIf { it > 0 } ?: return@forEach skip("Entrenos sin fecha")
                val trainingEntries = entries[training.id].orEmpty()
                val finish = training.long("finishDateTime") ?: 0
                val status = GymUpMapping.status(finish, start, training.long("plannedFrom"), now)
                val lastSet = trainingEntries
                    .flatMap { setsByEntry[it.id].orEmpty() }
                    .mapNotNull { it.long("finishDateTime") }
                    .maxOrNull()
                val day = training.long("day_id")?.let { days["gymup:day:$it"] }
                val workoutId = db.workouts().insert(
                    Workout(
                        programId = day?.first,
                        dayId = day?.second,
                        name = training.text("name") ?: training.text("landmark") ?: "Entreno",
                        status = status,
                        startedAt = start,
                        finishedAt = when {
                            status == WorkoutStatus.PLANNED -> null
                            finish > 0 -> maxOf(finish, start)
                            else -> maxOf(lastSet ?: start, start)
                        },
                        note = training.text("comment").orEmpty(),
                        importKey = key,
                    )
                )
                workouts++
                importEntries(workoutId, start, trainingEntries, setsByEntry)
            }
        }

        private suspend fun importEntries(workoutId: Long, start: Long, entries: List<Row>, setsByEntry: Map<Long?, List<Row>>) {
            var position = 0
            flatten(entries).forEach { (row, superset) ->
                val sourceSets = setsByEntry[row.id].orEmpty()
                val exerciseId = exerciseId(row.long("th_exercise_id"))
                if (exerciseId == null) {
                    skip("Ejercicios de entreno sin ejercicio reconocible")
                    if (sourceSets.isNotEmpty()) skip("Series de esos ejercicios", sourceSets.size)
                    return@forEach
                }
                val tracks = tracks(row, exerciseId)
                val entryId = db.workouts().insertExercise(
                    WorkoutExercise(
                        workoutId = workoutId,
                        exerciseId = exerciseId,
                        position = position++,
                        superset = superset,
                        target = row.text("rule").orEmpty(),
                        note = row.text("comment").orEmpty(),
                        tracks = tracks,
                        rests = rests(row),
                        finishedAt = row.long("finishDateTime")?.takeIf { it > 0 },
                    )
                )
                val converted = sourceSets.sortedBy { it.id }.mapIndexed { index, set ->
                    WorkoutSet(
                        workoutExerciseId = entryId,
                        weightKg = GymUpMapping.weightKg(set.double("weight"), set.double("koef1"), set.double("koef2")),
                        reps = GymUpMapping.reps(set.double("reps"), tracks.reps),
                        timeSec = GymUpMapping.timeSec(set.double("time")),
                        distanceM = set.double("distance")?.takeIf { it > 0 },
                        effort = GymUpMapping.effort(set.int("hard_sense")),
                        note = set.text("comment").orEmpty(),
                        completedAt = set.long("finishDateTime")?.takeIf { it > 0 } ?: (start + index),
                    )
                }
                db.workouts().insertSets(converted)
                sets += converted.size
            }
        }

        private suspend fun importMeasures(known: Set<String>) {
            val fixDays = rows("fixday").associate { it.id to it.long("fixDateTime") }
            rows("bparam").forEach { row ->
                val key = "gymup:bparam:${row.id}"
                if (key in known) {
                    existing++
                    return@forEach
                }
                val type = GymUpMapping.measure(row.int("th_bparam_id")) ?: return@forEach skip("Medidas de tipo personalizado")
                val value = row.double("size")
                val date = row.long("fixDateTime") ?: row.long("fixday_id")?.let { fixDays[it] }
                if (value == null || date == null) return@forEach skip("Medidas sin valor o sin fecha")
                db.body().upsertMeasure(
                    BodyMeasure(
                        type = type,
                        value = value,
                        measuredAt = date,
                        note = row.text("comment").orEmpty(),
                        importKey = key,
                    )
                )
                measures++
            }
        }

        private suspend fun importNotes(known: Set<String>) {
            rows("note").forEach { row ->
                val key = "gymup:note:${row.id}"
                if (key in known) {
                    existing++
                    return@forEach
                }
                val title = row.text("title").orEmpty()
                val text = row.text("text").orEmpty()
                if (title.isEmpty() && text.isEmpty()) return@forEach skip("Notas vacías")
                db.body().upsertNote(
                    Note(title = title, text = text, updatedAt = row.long("addingTime") ?: System.currentTimeMillis(), importKey = key)
                )
                notes++
            }
        }

        /** Los objetivos no tienen importKey: se reconocen por su contenido. */
        private suspend fun importGoals(old: List<Goal>) {
            val known = old.map { identity(it) }.toSet()
            rows("goal").forEach { row ->
                val goal = goal(row) ?: return@forEach skip("Objetivos incompletos o de tipo desconocido")
                if (identity(goal) in known) {
                    existing++
                    return@forEach
                }
                db.body().upsertGoal(goal)
                goals++
            }
        }

        private fun identity(g: Goal) = listOf(g.type, g.exerciseId, g.measure, g.targetValue, g.createdAt)

        private suspend fun goal(row: Row): Goal? {
            val type = GymUpMapping.goalType(row.int("type")) ?: return null
            val target = row.double("targetValue") ?: return null
            val created = row.long("setDateTime") ?: row.long("addingTime") ?: return null
            var exerciseId: Long? = null
            var measure: MeasureType? = null
            if (type == GoalType.MEASURE) {
                measure = GymUpMapping.measure(row.int("th_bparam_id")) ?: return null
            } else {
                exerciseId = exerciseId(row.long("th_exercise_id")) ?: return null
            }
            // En una medida, partir de cero falsearía el progreso.
            val start = row.double("startValue") ?: if (type == GoalType.MEASURE) return null else 0.0
            return Goal(
                type = type,
                exerciseId = exerciseId,
                measure = measure,
                startValue = start,
                targetValue = target,
                createdAt = created,
                deadline = row.long("endDateTime")?.takeIf { it > 0 },
                note = row.text("comment").orEmpty(),
            )
        }
    }

    private companion object {
        const val MAX_BYTES = 512L * 1024 * 1024
        const val MAX_ROWS = 500_000
        const val MAX_TEXT = 10_000

        private val REST = listOf("restTime", "restTimeAfterWarming", "restTimeAfterExercise")
        private val MEASURE = listOf("isMeasureWeight", "isMeasureDistance", "isMeasureTime", "isMeasureReps")
        private val ENTRY = listOf("_id", "hasChild", "parent_id", "th_exercise_id", "rule", "order_num") + REST + MEASURE

        val COLUMNS: Map<String, List<String>> = mapOf(
            "th_exercise" to listOf(
                "_id", "name", "mainMuscleWorked", "otherMuscles", "mechanicsType", "type", "equipment", "force", "level",
                "isAddedByUser", "isFavorite", "userComment",
            ),
            "program" to listOf("_id", "name", "comment", "userComment", "isAddedByUser", "addingTime"),
            "day" to listOf("_id", "program_id", "name", "comment", "userComment", "order_num"),
            "exercise" to ENTRY + "day_id",
            "training" to listOf("_id", "startDateTime", "name", "comment", "landmark", "day_id", "finishDateTime", "plannedFrom"),
            "workout" to ENTRY + listOf("training_id", "comment", "finishDateTime"),
            "set_" to listOf(
                "_id", "workout_id", "weight", "reps", "time", "distance", "hard_sense", "finishDateTime", "comment",
                "koef1", "koef2",
            ),
            "bparam" to listOf("_id", "fixDateTime", "th_bparam_id", "size", "comment", "fixday_id"),
            "fixday" to listOf("_id", "fixDateTime"),
            "note" to listOf("_id", "title", "text", "addingTime"),
            "goal" to listOf(
                "_id", "type", "setDateTime", "th_exercise_id", "th_bparam_id", "targetValue", "startValue", "comment",
                "endDateTime", "addingTime",
            ),
        )
    }
}
