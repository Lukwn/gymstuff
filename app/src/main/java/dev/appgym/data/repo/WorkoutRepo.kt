package dev.appgym.data.repo

import androidx.room.withTransaction
import dev.appgym.data.db.AppDatabase
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.db.WorkoutFull
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.planKey
import dev.appgym.domain.workoutKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Ciclo de vida de los entrenos: planificar, empezar, repetir y terminar. */
class WorkoutRepo(private val db: AppDatabase, private val illustrations: IllustrationRepo) {
    private val dao = db.workouts()

    /**
     * Crea un entreno a partir de un día de rutina ([dayId]) o vacío.
     * ACTIVE = se hace ahora, DONE = se apunta uno pasado, PLANNED = queda en el calendario.
     */
    suspend fun create(
        dayId: Long?,
        status: WorkoutStatus = WorkoutStatus.ACTIVE,
        startedAt: Long = System.currentTimeMillis(),
        name: String = "",
    ): Long {
        val inherited = mutableListOf<Pair<String, String>>()
        val workoutId = db.withTransaction {
            val day = dayId?.let { db.programs().getDay(it) }
            val id = dao.insert(
                Workout(
                    programId = day?.day?.programId,
                    dayId = day?.day?.id,
                    name = name.ifBlank { day?.day?.name ?: "Entreno libre" },
                    status = status,
                    startedAt = startedAt,
                    finishedAt = if (status == WorkoutStatus.DONE) startedAt + DEFAULT_LENGTH_MS else null,
                )
            )
            day?.exercises?.forEach { (plan, _) ->
                val entryId = dao.insertExercise(
                    WorkoutExercise(
                        workoutId = id, exerciseId = plan.exerciseId, position = plan.position, superset = plan.superset,
                        target = plan.target, note = plan.note, tracks = plan.tracks, rests = plan.rests,
                    )
                )
                inherited += planKey(plan.id) to workoutKey(entryId)
            }
            id
        }
        illustrations.copy(inherited)
        return workoutId
    }

    /** Copia los ejercicios de otro entreno, sin sus series. */
    suspend fun repeat(workoutId: Long, status: WorkoutStatus = WorkoutStatus.ACTIVE, startedAt: Long = System.currentTimeMillis()): Long? {
        val inherited = mutableListOf<Pair<String, String>>()
        val copyId = db.withTransaction {
            val source = dao.get(workoutId) ?: return@withTransaction null
            val id = dao.insert(
                source.workout.copy(id = 0, status = status, startedAt = startedAt, finishedAt = null, note = "", importKey = null)
            )
            source.exercises.forEach { (entry) ->
                val entryId = dao.insertExercise(entry.copy(id = 0, workoutId = id, finishedAt = null, referenceId = null))
                inherited += workoutKey(entry.id) to workoutKey(entryId)
            }
            id
        }
        illustrations.copy(inherited)
        return copyId
    }

    /** Con qué sesión se compara [entry]. Único sitio que lo decide: lo usan la pantalla, la sugerencia y la notificación. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun reference(workout: Workout, entry: WorkoutExercise): Flow<Reference?> =
        dao.sessionsBefore(entry.exerciseId, workout.id, workout.startedAt).distinctUntilChanged().flatMapLatest { sessions ->
            val picked = sessions.firstOrNull { it.entryId == entry.referenceId }
            val session = picked ?: sessions.firstOrNull()
            if (session == null) flowOf(null)
            else dao.observeExercise(session.entryId).map { row -> row?.let { Reference(session, it, chosen = picked != null) } }
        }

    suspend fun startPlanned(workout: Workout) =
        dao.update(workout.copy(status = WorkoutStatus.ACTIVE, startedAt = System.currentTimeMillis()))

    suspend fun finish(workout: Workout, at: Long = System.currentTimeMillis()) =
        dao.update(workout.copy(status = WorkoutStatus.DONE, finishedAt = maxOf(at, workout.startedAt)))

    suspend fun reopen(workout: Workout) =
        dao.update(workout.copy(status = WorkoutStatus.ACTIVE, finishedAt = null))

    /** Añade ejercicios al final con los valores por defecto de cada uno. */
    suspend fun addExercises(workoutId: Long, exerciseIds: List<Long>) = db.withTransaction {
        var position = (dao.get(workoutId)?.exercises?.maxOfOrNull { it.entry.position } ?: -1) + 1
        exerciseIds.forEach { id ->
            val e = db.exercises().get(id) ?: return@forEach
            dao.insertExercise(WorkoutExercise(workoutId = workoutId, exerciseId = id, position = position++, tracks = e.tracks))
        }
    }

    /** Con [grouped], la serie se junta con la última de [sets], las que ya tiene el ejercicio. */
    suspend fun addSet(set: WorkoutSet, sets: List<WorkoutSet> = emptyList(), grouped: Boolean = false): Long = db.withTransaction {
        // La nueva aún no tiene id: es la única con 0.
        val (added, others) = (if (grouped) joinWithPrevious(sets + set, set) else emptyList()).partition { it.id == 0L }
        dao.updateSets(others)
        dao.insertSet(added.firstOrNull() ?: set)
    }

    private companion object {
        const val DEFAULT_LENGTH_MS = 60 * 60 * 1000L
    }
}

/**
 * Las series que cambian al juntar [set] (y su grupo) con la anterior. [sets] son las de un ejercicio de entreno, en orden.
 */
fun joinWithPrevious(sets: List<WorkoutSet>, set: WorkoutSet): List<WorkoutSet> {
    val i = sets.indexOfFirst { it.id == set.id }
    if (i <= 0) return emptyList()
    val previous = sets[i - 1]
    val own = sets[i].setGroup
    if (own != null && own == previous.setGroup) return emptyList()
    val number = previous.setGroup ?: ((sets.maxOf { it.setGroup ?: 0 }) + 1)
    return sets
        .filter { it.id == previous.id || it.id == set.id || (own != null && it.setGroup == own) }
        .filter { it.setGroup != number }
        .map { it.copy(setGroup = number) }
}

/** [sets] tal como quedan al añadir [set], aún sin id; con [grouped], junta con la última. */
fun withSet(sets: List<WorkoutSet>, set: WorkoutSet, grouped: Boolean): List<WorkoutSet> {
    val all = sets + set
    val changed = if (grouped) joinWithPrevious(all, set).associateBy { it.id } else emptyMap()
    return all.map { changed[it.id] ?: it }
}

/** Las series que cambian al deshacer el grupo de [set]. */
fun splitGroup(sets: List<WorkoutSet>, set: WorkoutSet): List<WorkoutSet> {
    val number = sets.firstOrNull { it.id == set.id }?.setGroup ?: return emptyList()
    return sets.filter { it.setGroup == number }.map { it.copy(setGroup = null) }
}

val WorkoutFull.allSets: List<WorkoutSet> get() = unsorted.flatMap { it.unsorted }
