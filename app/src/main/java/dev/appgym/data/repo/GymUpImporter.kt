package dev.appgym.data.repo

import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.room.withTransaction
import dev.appgym.App
import dev.appgym.data.db.BodyMeasure
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Goal
import dev.appgym.data.db.Note
import dev.appgym.data.db.PlanExercise
import dev.appgym.data.db.Program
import dev.appgym.data.db.ProgramDay
import dev.appgym.data.db.ProgramFull
import dev.appgym.data.db.Rests
import dev.appgym.data.db.Tracks
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.GoalType
import dev.appgym.domain.GymUpCopies
import dev.appgym.domain.GymUpIdentity
import dev.appgym.domain.GymUpMapping
import dev.appgym.domain.MeasureType
import dev.appgym.domain.Muscle
import dev.appgym.domain.ProgramGoal
import dev.appgym.domain.WorkoutStatus
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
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
    /** Elementos distintos repetidos o importados antes: no se han duplicado. */
    val existing: Int,
    /** Entrenos que ya estaban y a los que se han añadido sus grupos de series. */
    val grouped: Int,
    val skipped: Int,
    val reasons: List<String>,
    /** Ficheros importados. */
    val files: Int,
    /** "nombre: motivo" de cada fichero que no se ha podido importar. */
    val failed: List<String>,
    /** Se ha cancelado antes de terminar: el resto de campos cuenta lo que sí se importó. */
    val cancelled: Boolean = false,
)

/** La copia en curso ([index] desde 1) y los entrenos nuevos hasta ahora. */
data class ImportProgress(val index: Int, val total: Int, val phase: ImportPhase, val workouts: Int)

/**
 * Importa copias de la app GymUp (bases SQLite). Los ficheros no son de fiar: cada uno se lee entero de una copia
 * temporal, tolerando tablas, columnas y valores ausentes, y se escribe en su propia transacción.
 */
class GymUpImporter(private val app: App) {
    private class Source(val uri: Uri, val name: String, val modified: Long)

    /** [cancelled] se consulta a menudo, desde otro hilo: al dar true se conserva lo importado y se termina. */
    suspend fun import(
        uris: List<Uri>,
        cancelled: () -> Boolean,
        onProgress: (ImportProgress) -> Unit,
    ): ImportSummary = withContext(Dispatchers.IO) {
        deleteLeftovers()
        val total = Tally()
        var files = 0
        var synced = false
        val failed = mutableListOf<String>()
        var firstError: Exception? = null
        fun fail(name: String, e: Exception) {
            if (e is CancellationException) throw e
            if (e !is UserError) Log.w("GymUpImporter", "No se pudo importar una copia", e)
            if (firstError == null) firstError = e
            failed += "$name: ${(e as? UserError)?.message ?: "Algo ha fallado al importarlo."}"
        }

        val pipeline = ImportPipeline(app.scope, cancelled)
        fun progress(index: Int, phase: ImportPhase) = onProgress(ImportProgress(index, uris.size, phase, total.workouts))

        progress(1, ImportPhase.PREPARING)
        // Los metadatos también salen del proveedor y pueden atascarse: lo que no llegue se queda sin fecha.
        val described = ConcurrentHashMap<Uri, Source>()
        val asked = pipeline.guard { transfer ->
            uris.forEachIndexed { index, uri ->
                described[uri] = describe(uri, transfer)
                transfer.advance()
                progress(index + 1, ImportPhase.PREPARING)
            }
        }
        if (!asked) return@withContext total.summary(0, failed, cancelled = true)

        // La copia más reciente va primero, para que gane la versión más nueva de cada dato.
        val sources = GymUpCopies.newestFirst(
            uris.map { described[it] ?: Source(it, fallbackName(it), 0) },
            { GymUpCopies.Info(it.name, it.modified) },
        )
        val outcome = pipeline.run(
            items = sources,
            newTemp = { File.createTempFile(TEMP_PREFIX, TEMP_SUFFIX, app.cacheDir) },
            download = { source, temp, transfer -> download(source.uri, temp, transfer) },
            import = { _, temp ->
                val data = read(temp)
                if (!synced) {
                    app.catalog.sync()
                    synced = true
                }
                total.add(Import(data).run())
                files++
            },
            onFailure = { source, e -> fail(source.name, e) },
            onPhase = ::progress,
        )

        if (files == 0 && !outcome.cancelled) {
            if (uris.size == 1) firstError?.let { throw it }
            if (outcome.stopped > 0) {
                throw UserError("Han fallado varias descargas seguidas y no se ha importado nada. Comprueba la conexión.")
            }
            throw UserError("Ninguno de los ficheros es una copia de GymUp válida.")
        }
        // Va delante para que no se pierda al recortar una lista larga.
        if (outcome.stopped > 0) {
            failed.add(0, "Se ha parado tras varios fallos de descarga: quedan ${outcome.stopped} copias sin importar")
        }
        total.summary(files, failed, outcome.cancelled)
    }

    /** Temporales de ejecuciones que no llegaron a borrarlos. */
    private fun deleteLeftovers() {
        app.cacheDir.listFiles()
            ?.filter { it.name.startsWith(TEMP_PREFIX) }
            ?.filter { it.name.endsWith(TEMP_SUFFIX) || it.name.endsWith("$TEMP_SUFFIX-journal") }
            ?.forEach { it.delete() }
    }

    private fun download(uri: Uri, temp: File, transfer: Transfer) {
        val signal = CancellationSignal()
        transfer.onAbandon { signal.cancel() }
        val descriptor = app.contentResolver.openFileDescriptor(uri, "r", signal)
            ?: throw UserError("No se puede leer ese fichero.")
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
            transfer.advance()
            temp.outputStream().use {
                try {
                    input.copyLimited(it, MAX_BYTES, transfer::advance)
                } catch (e: UserError) {
                    throw InvalidCopy(e)
                }
            }
        }
        if (!hasSqliteHeader(temp)) throw InvalidCopy(UserError("El fichero no es una copia de GymUp."))
    }

    /** Nombre y fecha de modificación, sin descargar el fichero. */
    private fun describe(uri: Uri, transfer: Transfer): Source {
        var name: String? = null
        var modified = 0L
        try {
            val signal = CancellationSignal()
            transfer.onAbandon { signal.cancel() }
            // Sin proyección: hay proveedores que fallan si se les pide una columna que no tienen.
            app.contentResolver.query(uri, null, null, null, null, signal)?.use {
                if (it.moveToFirst()) {
                    val nameColumn = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val dateColumn = it.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (nameColumn >= 0) name = it.getString(nameColumn)
                    if (dateColumn >= 0) modified = it.getLong(dateColumn)
                }
            }
        } catch (e: Exception) {
            Log.w("GymUpImporter", "No se pudieron leer los datos del fichero", e)
        }
        return Source(uri, name ?: fallbackName(uri), modified)
    }

    private fun fallbackName(uri: Uri): String = uri.lastPathSegment ?: "Fichero"

    // El gestor por defecto borra los ficheros dañados; el temporal ya se borra al terminar.
    private fun open(file: File): SQLiteDatabase =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY, DatabaseErrorHandler { })

    private fun read(file: File): Map<String, List<Row>> = try {
        open(file).use { db ->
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

    /** Contadores de una o varias copias. Lo repetido y lo omitido se cuentan como elementos distintos. */
    private class Tally {
        var programs = 0
        var workouts = 0
        var sets = 0
        var measures = 0
        var notes = 0
        var goals = 0
        var newExercises = 0
        var grouped = 0

        /** "tipo:id" de la fila nuestra. */
        val existing = mutableSetOf<String>()

        /** Motivo → identidad de origen. */
        val skipped = linkedMapOf<String, MutableSet<String>>()

        fun skip(reason: String, vararg identity: Any?) {
            skipped.getOrPut(reason) { mutableSetOf() }.add(identity.joinToString(":"))
        }

        fun add(other: Tally) {
            programs += other.programs
            workouts += other.workouts
            sets += other.sets
            measures += other.measures
            notes += other.notes
            goals += other.goals
            newExercises += other.newExercises
            grouped += other.grouped
            existing += other.existing
            other.skipped.forEach { (reason, items) -> skipped.getOrPut(reason) { mutableSetOf() }.addAll(items) }
        }

        fun summary(files: Int, failed: List<String>, cancelled: Boolean) = ImportSummary(
            programs, workouts, sets, measures, notes, goals, newExercises, existing.size, grouped,
            skipped.values.sumOf { it.size }, skipped.map { (reason, items) -> "$reason: ${items.size}" },
            files, failed, cancelled,
        )
    }

    /** La importación de una copia: estado de lo que ya había y contadores. */
    private inner class Import(private val data: Map<String, List<Row>>) {
        private val db = app.db
        private val tally = Tally()

        private val thExercises = rows("th_exercise").associateBy { it.id }
        private val exerciseIds = mutableMapOf<Long, Long>()
        private val exercises = mutableMapOf<Long, Exercise>()
        private val byGymupId = mutableMapOf<Int, Exercise>()
        private val byFactoryId = mutableMapOf<Int, Exercise>()
        private val byCatalogKey = mutableMapOf<String, Exercise>()
        private val exerciseKeys = mutableSetOf<String>()

        /** id de día de GymUp → (rutina, día) en nuestra base, solo de las rutinas de esta copia. */
        private val days = mutableMapOf<Long, Pair<Long, Long>>()

        private fun rows(table: String): List<Row> = data[table].orEmpty()

        suspend fun run(): Tally {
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
                importPrograms(oldPrograms)
                importWorkouts(oldWorkouts)
                importMeasures(oldMeasures)
                importNotes(oldNotes)
                importGoals(oldGoals)
            }
            return tally
        }

        private fun index(e: Exercise) {
            exercises[e.id] = e
            e.importKey?.let { exerciseKeys.add(it) }
            val gymupId = e.gymupId ?: return
            if (e.catalogKey != null) byGymupId.putIfAbsent(gymupId, e)
            else if (e.importKey?.startsWith("gymup:exercise:") == true) byFactoryId.putIfAbsent(gymupId, e)
        }

        private suspend fun importUserExercises() {
            db.exercises().catalog().forEach { e -> e.catalogKey?.let { byCatalogKey[it] = e } }
            val (custom, factory) = thExercises.values.partition { it.flag("isAddedByUser") }

            val valid = custom.filter { it.id in 1..Int.MAX_VALUE }
            val own = exercises.values.filter { it.catalogKey == null }
            val known = own.filter { it.gymupId == null }
                .mapNotNull { GymUpIdentity.knownExercise(it.importKey, it.id, it.name) } +
                own.filter { it.importKey == null }.map { GymUpIdentity.unkeyedExercise(it.id, it.name) }
            val matches = GymUpIdentity.matchExercises(
                valid.map { GymUpIdentity.CustomExercise(it.id, exerciseName(it, custom = true)) },
                known,
            )
            valid.zip(matches).forEach { (row, match) ->
                exerciseIds[row.id] = if (match != null) {
                    tally.existing.add("exercise:${match.rowId}")
                    match.rowId
                } else {
                    val key = GymUpIdentity.exerciseKey(row.id, exerciseName(row, custom = true))
                    create(row, GymUpIdentity.unique(key, exerciseKeys), custom = true)
                }
            }

            // Favoritos y notas sobre ejercicios del catálogo, sin pisar lo que ya haya.
            factory.filter { it.flag("isFavorite") || it.text("userComment") != null }.forEach { row ->
                val current = byGymupId[row.id.toInt()] ?: return@forEach
                val changed = current.copy(
                    isFavorite = current.isFavorite || row.flag("isFavorite"),
                    note = current.note.ifBlank { row.text("userComment").orEmpty() },
                )
                if (changed != current) db.exercises().update(changed)
            }
        }

        /** Nuestro ejercicio para un th_exercise_id, si ya existe. Los propios ya están resueltos. */
        private fun knownExerciseId(thId: Long?): Long? {
            if (thId == null || thId <= 0 || thId > Int.MAX_VALUE) return null
            exerciseIds[thId]?.let { return it }
            val factoryId = thId.toInt()
            val found = byFactoryId[factoryId] ?: byGymupId[factoryId]
                ?: GymUpMapping.catalogKeys[factoryId]?.let { byCatalogKey[it] }
            return found?.id
        }

        /** Como [knownExerciseId], pero lo crea si hace falta. */
        private suspend fun exerciseId(thId: Long?): Long? {
            if (thId == null || thId <= 0 || thId > Int.MAX_VALUE) return null
            val id = knownExerciseId(thId)
                ?: thExercises[thId]?.let {
                    create(it, GymUpIdentity.unique(GymUpIdentity.factoryKey(thId), exerciseKeys), custom = false)
                }
                ?: return null
            exerciseIds[thId] = id
            return id
        }

        private fun muscle(row: Row) = GymUpMapping.muscle(row.int("mainMuscleWorked")) ?: Muscle.ABDOMINALS

        private fun exerciseName(row: Row, custom: Boolean) =
            row.text("name").takeIf { custom } ?: GymUpMapping.exerciseName(row.id.toInt(), muscle(row))

        private suspend fun create(row: Row, importKey: String, custom: Boolean): Long {
            val muscle = muscle(row)
            val equipment = GymUpMapping.equipment(row.int("equipment"))
            val category = GymUpMapping.category(row.int("type"))
            val exercise = Exercise(
                name = exerciseName(row, custom),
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
            tally.newExercises++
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

        private suspend fun importPrograms(old: List<ProgramFull>) {
            val keys = old.mapNotNull { it.program.importKey }.toMutableSet()
            val dayKeys = old.flatMap { p -> p.unsorted.mapNotNull { it.day.importKey } }.toMutableSet()
            val known = old.mapNotNull { with(it.program) { GymUpIdentity.knownProgram(importKey, id, createdAt, name) } }
            val knownDays = old.flatMap { p ->
                p.unsorted.mapNotNull { GymUpIdentity.knownDay(it.day.importKey, it.day.id, p.program.id) }
            }
            val sourceDays = rows("day").groupBy { it.long("program_id") }
            val sourcePlans = rows("exercise").groupBy { it.long("day_id") }
            var position = db.programs().count()
            // El resto de programas son las plantillas que trae GymUp de fábrica.
            val source = rows("program").filter { it.long("addingTime") != null || it.flag("isAddedByUser") }.map {
                it to GymUpIdentity.Program(it.id, it.long("addingTime")?.takeIf { t -> t > 0 }, it.text("name") ?: "Rutina importada")
            }
            val matches = GymUpIdentity.matchPrograms(source.map { it.second }, known)

            source.zip(matches).forEach { (entry, match) ->
                val (program, incoming) = entry
                if (match != null) tally.existing.add("program:${match.rowId}")
                val programId = match?.rowId ?: db.programs().upsert(
                    Program(
                        name = incoming.name,
                        description = comments(program),
                        goal = ProgramGoal.GENERAL,
                        position = position++,
                        createdAt = incoming.addingTime ?: System.currentTimeMillis(),
                        importKey = GymUpIdentity.unique(GymUpIdentity.programKey(program.id, incoming.addingTime), keys),
                    )
                ).also { tally.programs++ }

                val programDays = sourceDays[program.id].orEmpty().sortedBy { it.long("order_num") ?: 0 }
                val dayMatches = GymUpIdentity.matchDays(programDays.map { it.id }, programId, knownDays)
                programDays.zip(dayMatches).forEachIndexed { index, (day, dayMatch) ->
                    val dayId = dayMatch?.rowId ?: db.programs().upsertDay(
                        ProgramDay(
                            programId = programId,
                            name = day.text("name") ?: "Día ${index + 1}",
                            note = comments(day),
                            position = index,
                            importKey = GymUpIdentity.unique(
                                GymUpIdentity.dayKey(day.id, incoming.addingTime, program.id), dayKeys,
                            ),
                        )
                    ).also { importPlan(it, sourcePlans[day.id].orEmpty(), "${incoming.addingTime}:${day.id}") }
                    days[day.id] = programId to dayId
                }
            }
        }

        private suspend fun importPlan(dayId: Long, plan: List<Row>, origin: String) {
            var position = 0
            flatten(plan).forEach { (row, superset) ->
                val exerciseId = exerciseId(row.long("th_exercise_id"))
                    ?: return@forEach tally.skip("Ejercicios de rutina sin ejercicio reconocible", origin, row.id)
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

        private suspend fun importWorkouts(old: List<Workout>) {
            val keys = old.mapNotNull { it.importKey }.toMutableSet()
            val known = old.mapNotNull {
                GymUpIdentity.knownTraining(it.importKey, it.id, it.startedAt, it.name, it.status == WorkoutStatus.PLANNED)
            }
            val entries = rows("workout").groupBy { it.long("training_id") }
            val setsByEntry = rows("set_").groupBy { it.long("workout_id") }
            val now = System.currentTimeMillis()
            val source = rows("training").mapNotNull { training ->
                val start = training.long("startDateTime")?.takeIf { it > 0 }
                if (start == null) {
                    tally.skip("Entrenos sin fecha", training.id, training.text("name"))
                    return@mapNotNull null
                }
                val status = GymUpMapping.status(
                    training.long("finishDateTime") ?: 0, start, training.long("plannedFrom"), now,
                )
                val name = training.text("name") ?: training.text("landmark") ?: "Entreno"
                Triple(training, GymUpIdentity.Training(training.id, start, name, status == WorkoutStatus.PLANNED), status)
            }
            val matches = GymUpIdentity.matchTrainings(source.map { it.second }, known)

            source.zip(matches).forEach { (entry, match) ->
                val (training, incoming, status) = entry
                if (match != null) {
                    // Aquí seguía planificado y en esta copia ya está hecho: se sustituye, o se perderían sus series.
                    val pending = if (match.planned && !incoming.planned) db.workouts().get(match.rowId) else null
                    if (pending == null || pending.exercises.any { it.sets.isNotEmpty() }) {
                        tally.existing.add("workout:${match.rowId}")
                        completeGroups(match.rowId, incoming.start, entries[training.id].orEmpty(), setsByEntry)
                        return@forEach
                    }
                    db.workouts().delete(pending.workout)
                    pending.workout.importKey?.let { keys.remove(it) }
                }
                val start = incoming.start
                val trainingEntries = entries[training.id].orEmpty()
                val finish = training.long("finishDateTime") ?: 0
                val lastSet = trainingEntries
                    .flatMap { setsByEntry[it.id].orEmpty() }
                    .mapNotNull { it.long("finishDateTime") }
                    .maxOrNull()
                val day = training.long("day_id")?.let { days[it] }
                val workoutId = db.workouts().insert(
                    Workout(
                        programId = day?.first,
                        dayId = day?.second,
                        name = incoming.name,
                        status = status,
                        startedAt = start,
                        finishedAt = when {
                            status == WorkoutStatus.PLANNED -> null
                            finish > 0 -> maxOf(finish, start)
                            else -> maxOf(lastSet ?: start, start)
                        },
                        note = training.text("comment").orEmpty(),
                        importKey = GymUpIdentity.unique(GymUpIdentity.trainingKey(training.id, start), keys),
                    )
                )
                tally.workouts++
                importEntries(workoutId, start, trainingEntries, setsByEntry)
            }
        }

        private suspend fun importEntries(workoutId: Long, start: Long, entries: List<Row>, setsByEntry: Map<Long?, List<Row>>) {
            var position = 0
            flatten(entries).forEach { (row, superset) ->
                val sourceSets = setsByEntry[row.id].orEmpty()
                val exerciseId = exerciseId(row.long("th_exercise_id"))
                if (exerciseId == null) {
                    tally.skip("Ejercicios de entreno sin ejercicio reconocible", start, row.id)
                    sourceSets.forEach { tally.skip("Series de esos ejercicios", start, row.id, it.id) }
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
                val sorted = sourceSets.sortedBy { it.id }
                val groups = setGroups(sorted)
                val converted = sorted.mapIndexed { index, set ->
                    WorkoutSet(
                        workoutExerciseId = entryId,
                        weightKg = GymUpMapping.weightKg(set.double("weight"), set.double("koef1"), set.double("koef2")),
                        reps = GymUpMapping.reps(set.double("reps"), tracks.reps),
                        timeSec = GymUpMapping.timeSec(set.double("time")),
                        distanceM = set.double("distance")?.takeIf { it > 0 },
                        effort = GymUpMapping.effort(set.int("hard_sense")),
                        note = set.text("comment").orEmpty(),
                        completedAt = completedAt(set, start, index),
                        setGroup = groups[index],
                    )
                }
                db.workouts().insertSets(converted)
                tally.sets += converted.size
            }
        }

        private fun setGroups(sorted: List<Row>) = GymUpMapping.setGroups(sorted.map { it.long("bindTime") })

        private fun completedAt(set: Row, start: Long, index: Int): Long =
            set.long("finishDateTime")?.takeIf { it > 0 } ?: (start + index)

        /**
         * Pone los grupos a un entreno que ya estaba. Las series se reconocen por su hora; un ejercicio que no case
         * entero o que ya tenga algún grupo se deja como está.
         */
        private suspend fun completeGroups(workoutId: Long, start: Long, entries: List<Row>, setsByEntry: Map<Long?, List<Row>>) {
            val incoming = flatten(entries).mapNotNull { (row, _) ->
                val sorted = setsByEntry[row.id].orEmpty().sortedBy { it.id }
                val times = setGroups(sorted).mapIndexedNotNull { index, group ->
                    group?.let { completedAt(sorted[index], start, index) to it }
                }
                if (times.isEmpty()) null else row to times
            }
            if (incoming.isEmpty()) return
            val ours = db.workouts().get(workoutId)?.exercises ?: return
            val used = mutableSetOf<Long>()
            val changed = mutableListOf<WorkoutSet>()
            incoming.forEach { (row, times) ->
                val exerciseId = knownExerciseId(row.long("th_exercise_id")) ?: return@forEach
                for (entry in ours) {
                    if (entry.entry.exerciseId != exerciseId || entry.entry.id in used) continue
                    val byTime = entry.sets.groupBy { it.completedAt }
                    val matched = times.mapNotNull { (at, group) -> byTime[at]?.singleOrNull()?.copy(setGroup = group) }
                    if (matched.size != times.size || matched.distinctBy { it.id }.size != times.size) continue
                    used += entry.entry.id
                    if (entry.sets.none { it.setGroup != null }) changed += matched
                    break
                }
            }
            if (changed.isEmpty()) return
            db.workouts().updateSets(changed)
            tally.grouped++
        }

        private suspend fun importMeasures(old: List<BodyMeasure>) {
            val keys = old.mapNotNull { it.importKey }.toMutableSet()
            val known = old.mapNotNull { GymUpIdentity.knownMeasure(it.importKey, it.id, it.type, it.measuredAt, it.value) }
            val fixDays = rows("fixday").associate { it.id to it.long("fixDateTime") }
            val source = rows("bparam").mapNotNull { row ->
                val type = GymUpMapping.measure(row.int("th_bparam_id"))
                val value = row.double("size")
                val date = row.long("fixDateTime") ?: row.long("fixday_id")?.let { fixDays[it] }
                val reason = when {
                    type == null -> "Medidas de tipo personalizado"
                    value == null || date == null -> "Medidas sin valor o sin fecha"
                    else -> return@mapNotNull row to GymUpIdentity.Measure(row.id, type, date, value)
                }
                tally.skip(reason, row.id, row.int("th_bparam_id"), date, value)
                null
            }
            val matches = GymUpIdentity.matchMeasures(source.map { it.second }, known)

            source.zip(matches).forEach { (entry, match) ->
                val (row, incoming) = entry
                if (match != null) {
                    tally.existing.add("measure:${match.rowId}")
                    return@forEach
                }
                db.body().upsertMeasure(
                    BodyMeasure(
                        type = incoming.type,
                        value = incoming.value,
                        measuredAt = incoming.date,
                        note = row.text("comment").orEmpty(),
                        importKey = GymUpIdentity.unique(
                            GymUpIdentity.measureKey(incoming.id, incoming.type, incoming.date), keys,
                        ),
                    )
                )
                tally.measures++
            }
        }

        private suspend fun importNotes(old: List<Note>) {
            val keys = old.mapNotNull { it.importKey }.toMutableSet()
            val known = old.mapNotNull { GymUpIdentity.knownNote(it.importKey, it.id, it.updatedAt, it.title, it.text) }
            val source = rows("note").mapNotNull { row ->
                val title = row.text("title").orEmpty()
                val text = row.text("text").orEmpty()
                if (title.isEmpty() && text.isEmpty()) {
                    tally.skip("Notas vacías", row.id, row.long("addingTime"))
                    return@mapNotNull null
                }
                GymUpIdentity.Note(row.id, row.long("addingTime")?.takeIf { it > 0 }, title, text)
            }
            val matches = GymUpIdentity.matchNotes(source, known)

            source.zip(matches).forEach { (note, match) ->
                if (match != null) {
                    tally.existing.add("note:${match.rowId}")
                    return@forEach
                }
                db.body().upsertNote(
                    Note(
                        title = note.title,
                        text = note.text,
                        updatedAt = note.addingTime ?: System.currentTimeMillis(),
                        importKey = GymUpIdentity.unique(GymUpIdentity.noteKey(note.id, note.addingTime), keys),
                    )
                )
                tally.notes++
            }
        }

        /** Los objetivos no tienen importKey: se reconocen por su contenido. */
        private suspend fun importGoals(old: List<Goal>) {
            val known = old.associate { identity(it) to it.id }
            rows("goal").forEach { row ->
                val goal = goal(row) ?: return@forEach tally.skip(
                    "Objetivos incompletos o de tipo desconocido",
                    row.id, row.int("type"), row.long("setDateTime"), row.long("addingTime"), row.double("targetValue"),
                )
                val knownId = known[identity(goal)]
                if (knownId != null) {
                    tally.existing.add("goal:$knownId")
                    return@forEach
                }
                db.body().upsertGoal(goal)
                tally.goals++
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
        const val TEMP_PREFIX = "gymup"
        const val TEMP_SUFFIX = ".db"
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
                "koef1", "koef2", "bindTime",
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
