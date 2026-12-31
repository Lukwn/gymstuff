package dev.appgym.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import dev.appgym.domain.MeasureType
import kotlinx.coroutines.flow.Flow

data class MaxWeight(val exerciseId: Long, val weightKg: Double)

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercise ORDER BY name COLLATE NOCASE")
    fun all(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercise WHERE id = :id")
    fun observe(id: Long): Flow<Exercise?>

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun get(id: Long): Exercise?

    @Query("SELECT * FROM exercise WHERE catalogKey IS NOT NULL")
    suspend fun catalog(): List<Exercise>

    @Query("SELECT exerciseId FROM workout_exercise GROUP BY exerciseId ORDER BY MAX(id) DESC")
    fun recentIds(): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM workout_exercise WHERE exerciseId = :id")
    suspend fun usage(id: Long): Int

    @Query("SELECT id FROM plan_exercise WHERE exerciseId = :id")
    fun planIds(id: Long): Flow<List<Long>>

    @Query("SELECT id FROM workout_exercise WHERE exerciseId = :id")
    fun workoutEntryIds(id: Long): Flow<List<Long>>

    @Insert
    suspend fun insert(e: Exercise): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(e: List<Exercise>)

    @Update
    suspend fun update(e: Exercise)

    @Update
    suspend fun updateAll(e: List<Exercise>)

    @Query("UPDATE exercise SET weightStepKg = :kg WHERE id = :id")
    suspend fun setWeightStep(id: Long, kg: Double?)

    @Query("UPDATE exercise SET barKg = :kg WHERE id = :id")
    suspend fun setBarWeight(id: Long, kg: Double?)

    @Query("UPDATE exercise SET unilateral = :value WHERE id = :id")
    suspend fun setUnilateral(id: Long, value: Boolean)

    @Query("UPDATE exercise SET stallMutedAt = :at WHERE id = :id")
    suspend fun muteStall(id: Long, at: Long)

    @Delete
    suspend fun delete(e: Exercise)
}

@Dao
interface ProgramDao {
    @Transaction
    @Query("SELECT * FROM program ORDER BY position, createdAt DESC")
    fun all(): Flow<List<ProgramFull>>

    @Transaction
    @Query("SELECT * FROM program WHERE id = :id")
    fun observe(id: Long): Flow<ProgramFull?>

    @Transaction
    @Query("SELECT * FROM program WHERE id = :id")
    suspend fun get(id: Long): ProgramFull?

    @Transaction
    @Query("SELECT * FROM program_day WHERE id = :id")
    fun observeDay(id: Long): Flow<DayFull?>

    @Transaction
    @Query("SELECT * FROM program_day WHERE id = :id")
    suspend fun getDay(id: Long): DayFull?

    @Transaction
    @Query("SELECT * FROM plan_exercise WHERE id = :id")
    fun observePlan(id: Long): Flow<PlanExerciseFull?>

    @Query("SELECT target FROM plan_exercise WHERE exerciseId = :exerciseId AND target != ''")
    fun targetsOf(exerciseId: Long): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM program")
    suspend fun count(): Int

    @Upsert suspend fun upsert(p: Program): Long
    @Upsert suspend fun upsertDay(d: ProgramDay): Long
    @Upsert suspend fun upsertPlan(e: PlanExercise): Long
    @Update suspend fun updatePrograms(p: List<Program>)
    @Update suspend fun updateDays(d: List<ProgramDay>)
    @Update suspend fun updatePlans(e: List<PlanExercise>)
    @Delete suspend fun delete(p: Program)
    @Delete suspend fun deleteDay(d: ProgramDay)
    @Delete suspend fun deletePlan(e: PlanExercise)
}

@Dao
interface WorkoutDao {
    @Transaction
    @Query("SELECT * FROM workout ORDER BY startedAt DESC")
    fun all(): Flow<List<WorkoutFull>>

    @Query("SELECT * FROM workout ORDER BY startedAt DESC")
    fun headers(): Flow<List<Workout>>

    @Transaction
    @Query("SELECT * FROM workout WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    fun active(): Flow<WorkoutFull?>

    @Query("SELECT id FROM workout WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    suspend fun activeId(): Long?

    @Transaction
    @Query("SELECT * FROM workout WHERE id = :id")
    fun observe(id: Long): Flow<WorkoutFull?>

    @Transaction
    @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun get(id: Long): WorkoutFull?

    /** Para exportar el historial. */
    @Transaction
    @Query("SELECT * FROM workout WHERE startedAt >= :from AND status != 'PLANNED' ORDER BY startedAt, id")
    suspend fun since(from: Long): List<WorkoutFull>

    /** Veces anteriores (con series) de un ejercicio en entrenos terminados, la más reciente primero. */
    @Query(
        """SELECT we.id AS entryId, w.id AS workoutId, w.name AS name, w.startedAt AS startedAt
           FROM workout_exercise we JOIN workout w ON w.id = we.workoutId
           WHERE we.exerciseId = :exerciseId AND w.status = 'DONE' AND w.id != :exceptWorkoutId AND w.startedAt < :before
           AND EXISTS (SELECT 1 FROM workout_set s WHERE s.workoutExerciseId = we.id)
           ORDER BY w.startedAt DESC, we.id DESC"""
    )
    fun sessionsBefore(exerciseId: Long, exceptWorkoutId: Long, before: Long): Flow<List<PastSession>>

    @Transaction
    @Query("SELECT * FROM workout_exercise WHERE id = :id")
    fun observeExercise(id: Long): Flow<WorkoutExerciseFull?>

    @Query("UPDATE workout_exercise SET referenceId = :referenceId WHERE id = :id")
    suspend fun setReference(id: Long, referenceId: Long?)

    @Query(SET_ROWS + " ORDER BY w.startedAt, s.completedAt")
    fun setRows(): Flow<List<SetRow>>

    @Query(SET_ROWS + " AND e.id = :exerciseId ORDER BY w.startedAt, s.completedAt")
    fun setRowsOf(exerciseId: Long): Flow<List<SetRow>>

    /** La serie más pesada de cada ejercicio en entrenos terminados. */
    @Query(
        """SELECT we.exerciseId AS exerciseId, MAX(s.weightKg) AS weightKg
           FROM workout_set s JOIN workout_exercise we ON we.id = s.workoutExerciseId
           JOIN workout w ON w.id = we.workoutId
           WHERE w.status = 'DONE' AND s.weightKg IS NOT NULL GROUP BY we.exerciseId"""
    )
    fun maxWeights(): Flow<List<MaxWeight>>

    @Insert suspend fun insert(w: Workout): Long
    @Insert suspend fun insertExercise(e: WorkoutExercise): Long
    @Insert suspend fun insertSet(s: WorkoutSet): Long
    @Insert suspend fun insertSets(s: List<WorkoutSet>)
    @Update suspend fun update(w: Workout)
    @Update suspend fun updateExercise(e: WorkoutExercise)
    @Update suspend fun updateExercises(e: List<WorkoutExercise>)
    @Update suspend fun updateSet(s: WorkoutSet)
    @Update suspend fun updateSets(s: List<WorkoutSet>)
    @Delete suspend fun delete(w: Workout)
    @Delete suspend fun deleteExercise(e: WorkoutExercise)
    @Delete suspend fun deleteSet(s: WorkoutSet)

    companion object {
        const val SET_ROWS = """SELECT s.id AS setId, w.id AS workoutId, we.id AS workoutExerciseId, e.id AS exerciseId,
            w.startedAt AS startedAt, e.muscle AS muscle, e.secondary AS secondary, s.weightKg AS weightKg, s.reps AS reps,
            s.timeSec AS timeSec, s.distanceM AS distanceM, s.effort AS effort, s.setGroup AS setGroup
            FROM workout_set s JOIN workout_exercise we ON we.id = s.workoutExerciseId
            JOIN workout w ON w.id = we.workoutId JOIN exercise e ON e.id = we.exerciseId
            WHERE w.status = 'DONE'"""
    }
}

@Dao
interface BodyDao {
    @Query("SELECT * FROM body_measure ORDER BY measuredAt DESC")
    fun measures(): Flow<List<BodyMeasure>>

    @Query("SELECT * FROM body_measure WHERE type = :type ORDER BY measuredAt DESC")
    fun measuresOf(type: MeasureType): Flow<List<BodyMeasure>>

    @Upsert suspend fun upsertMeasure(m: BodyMeasure): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertMeasures(list: List<BodyMeasure>)
    @Delete suspend fun deleteMeasure(m: BodyMeasure)

    @Query("SELECT * FROM body_photo ORDER BY takenAt DESC")
    fun photos(): Flow<List<BodyPhoto>>

    @Upsert suspend fun upsertPhoto(p: BodyPhoto): Long
    @Delete suspend fun deletePhoto(p: BodyPhoto)

    @Query("SELECT * FROM goal ORDER BY createdAt DESC")
    fun goals(): Flow<List<Goal>>

    @Upsert suspend fun upsertGoal(g: Goal): Long
    @Delete suspend fun deleteGoal(g: Goal)

    @Query("SELECT * FROM note ORDER BY isPinned DESC, updatedAt DESC")
    fun notes(): Flow<List<Note>>

    @Query("SELECT * FROM note WHERE id = :id")
    suspend fun note(id: Long): Note?

    @Upsert suspend fun upsertNote(n: Note): Long
    @Delete suspend fun deleteNote(n: Note)
}
