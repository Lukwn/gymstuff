package dev.appgym.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import dev.appgym.domain.Category
import dev.appgym.domain.Equipment
import dev.appgym.domain.Force
import dev.appgym.domain.GoalType
import dev.appgym.domain.Level
import dev.appgym.domain.MeasureType
import dev.appgym.domain.Mechanic
import dev.appgym.domain.Muscle
import dev.appgym.domain.ProgramGoal
import dev.appgym.domain.SetValues
import dev.appgym.domain.WorkoutStatus
import kotlinx.serialization.Serializable

// Unidades: kg, m, cm, segundos. Fechas: epoch en milisegundos.
// importKey identifica filas traídas de otra app para no duplicarlas al reimportar.

/** Qué se registra en cada serie. */
@Serializable
data class Tracks(
    val weight: Boolean = true,
    val reps: Boolean = true,
    val time: Boolean = false,
    val distance: Boolean = false,
)

/** Descansos en segundos; null = valor global de Ajustes. */
@Serializable
data class Rests(
    val work: Int? = null,
    val warmup: Int? = null,
    val afterExercise: Int? = null,
    /** De un lado al otro; 0 = sin descanso. */
    val sides: Int? = null,
)

@Serializable
@Entity(
    tableName = "exercise",
    indices = [Index("catalogKey", unique = true), Index("gymupId"), Index("importKey", unique = true)],
)
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Clave del catálogo incluido; null en los creados por el usuario. */
    val catalogKey: String? = null,
    val name: String,
    val nameEn: String? = null,
    /** Otros nombres de un ejercicio propio, para encontrarlo al buscar. */
    @ColumnInfo(defaultValue = "") val alias: String = "",
    val muscle: Muscle,
    val secondary: List<Muscle> = emptyList(),
    val equipment: Equipment = Equipment.OTHER,
    val category: Category = Category.STRENGTH,
    val mechanic: Mechanic? = null,
    val force: Force? = null,
    val level: Level? = null,
    val instructions: String = "",
    @Embedded(prefix = "track_") val tracks: Tracks = Tracks(),
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    /** El usuario ha cambiado los datos del catálogo: las actualizaciones no los pisan. */
    val isEdited: Boolean = false,
    /** Notas personales: ajuste de máquina, agarre... */
    val note: String = "",
    val photoPath: String? = null,
    val gymupId: Int? = null,
    val importKey: String? = null,
    /** Salto de peso propio; null = se deduce del historial. */
    val weightStepKg: Double? = null,
    /** Cuándo se ignoró el aviso de estancamiento. */
    val stallMutedAt: Long? = null,
    /** Lo que pesa sin discos; null = lo de la ilustración. */
    val barKg: Double? = null,
    /** Se hace un brazo o una pierna y luego el otro: las dos series van en un grupo. */
    @ColumnInfo(defaultValue = "0") val unilateral: Boolean = false,
) {
    val isCustom: Boolean get() = catalogKey == null
}

@Entity(tableName = "program", indices = [Index("importKey", unique = true)])
data class Program(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val goal: ProgramGoal = ProgramGoal.HYPERTROPHY,
    val position: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val importKey: String? = null,
)

@Entity(
    tableName = "program_day",
    foreignKeys = [ForeignKey(Program::class, ["id"], ["programId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("programId"), Index("importKey", unique = true)],
)
data class ProgramDay(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long,
    val name: String,
    val note: String = "",
    val position: Int = 0,
    val importKey: String? = null,
)

/** Ejercicio planificado dentro de un día. */
@Entity(
    tableName = "plan_exercise",
    foreignKeys = [
        ForeignKey(ProgramDay::class, ["id"], ["dayId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Exercise::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("dayId"), Index("exerciseId")],
)
data class PlanExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayId: Long,
    val exerciseId: Long,
    val position: Int = 0,
    /** Ejercicios contiguos del mismo día con igual número forman superserie. */
    val superset: Int? = null,
    /** Texto libre: "4x8-10". Si empieza por "Nx" fija el número de series previstas. */
    val target: String = "",
    val note: String = "",
    @Embedded(prefix = "track_") val tracks: Tracks = Tracks(),
    @Embedded(prefix = "rest_") val rests: Rests = Rests(),
)

@Entity(
    tableName = "workout",
    foreignKeys = [
        ForeignKey(Program::class, ["id"], ["programId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(ProgramDay::class, ["id"], ["dayId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("programId"), Index("dayId"), Index("startedAt"), Index("status"), Index("importKey", unique = true)],
)
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long? = null,
    val dayId: Long? = null,
    val name: String,
    val status: WorkoutStatus,
    /** Si está PLANNED, la fecha prevista. */
    val startedAt: Long,
    val finishedAt: Long? = null,
    val note: String = "",
    val importKey: String? = null,
) {
    val durationSec: Long? get() = finishedAt?.let { ((it - startedAt) / 1000).coerceAtLeast(0) }
}

@Entity(
    tableName = "workout_exercise",
    foreignKeys = [
        ForeignKey(Workout::class, ["id"], ["workoutId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Exercise::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class WorkoutExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: Long,
    val position: Int = 0,
    val superset: Int? = null,
    val target: String = "",
    val note: String = "",
    @Embedded(prefix = "track_") val tracks: Tracks = Tracks(),
    @Embedded(prefix = "rest_") val rests: Rests = Rests(),
    val finishedAt: Long? = null,
    /** La sesión anterior (otra fila de esta tabla) elegida para comparar; null = la automática. */
    val referenceId: Long? = null,
)

@Entity(
    tableName = "workout_set",
    foreignKeys = [ForeignKey(WorkoutExercise::class, ["id"], ["workoutExerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("workoutExerciseId")],
)
data class WorkoutSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    override val workoutExerciseId: Long,
    override val weightKg: Double? = null,
    override val reps: Double? = null,
    override val timeSec: Int? = null,
    override val distanceM: Double? = null,
    /** [dev.appgym.domain.Effort.value] */
    override val effort: Int? = null,
    val note: String = "",
    val completedAt: Long = System.currentTimeMillis(),
    /** Series del mismo ejercicio con igual número cuentan como una sola: un brazo y luego el otro. */
    override val setGroup: Int? = null,
) : SetValues

@Entity(tableName = "body_measure", indices = [Index("type"), Index("importKey", unique = true)])
data class BodyMeasure(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: MeasureType,
    val value: Double,
    val measuredAt: Long,
    val note: String = "",
    val importKey: String? = null,
)

@Entity(tableName = "body_photo")
data class BodyPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Nombre de fichero dentro de filesDir/photos. */
    val fileName: String,
    val takenAt: Long,
    val pose: String = "",
    val note: String = "",
)

@Entity(
    tableName = "goal",
    foreignKeys = [ForeignKey(Exercise::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("exerciseId")],
)
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: GoalType,
    /** null si type = MEASURE. */
    val exerciseId: Long? = null,
    /** Solo si type = MEASURE. */
    val measure: MeasureType? = null,
    val startValue: Double,
    val targetValue: Double,
    val createdAt: Long = System.currentTimeMillis(),
    val deadline: Long? = null,
    val note: String = "",
)

@Entity(tableName = "note", indices = [Index("importKey", unique = true)])
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val text: String = "",
    val isPinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val importKey: String? = null,
)

// --- Lecturas compuestas ---

data class PlanExerciseFull(
    @Embedded val plan: PlanExercise,
    @Relation(parentColumn = "exerciseId", entityColumn = "id") val exercise: Exercise,
)

data class DayFull(
    @Embedded val day: ProgramDay,
    @Relation(entity = PlanExercise::class, parentColumn = "id", entityColumn = "dayId")
    val unsorted: List<PlanExerciseFull>,
) {
    val exercises: List<PlanExerciseFull> get() = unsorted.sortedBy { it.plan.position }
}

data class ProgramFull(
    @Embedded val program: Program,
    @Relation(entity = ProgramDay::class, parentColumn = "id", entityColumn = "programId")
    val unsorted: List<DayFull>,
) {
    val days: List<DayFull> get() = unsorted.sortedBy { it.day.position }
}

data class WorkoutExerciseFull(
    @Embedded val entry: WorkoutExercise,
    @Relation(parentColumn = "exerciseId", entityColumn = "id") val exercise: Exercise,
    @Relation(parentColumn = "id", entityColumn = "workoutExerciseId") val unsorted: List<WorkoutSet>,
) {
    val sets: List<WorkoutSet> get() = unsorted.sortedWith(compareBy({ it.completedAt }, { it.id }))
}

data class WorkoutFull(
    @Embedded val workout: Workout,
    @Relation(entity = WorkoutExercise::class, parentColumn = "id", entityColumn = "workoutId")
    val unsorted: List<WorkoutExerciseFull>,
) {
    val exercises: List<WorkoutExerciseFull> get() = unsorted.sortedBy { it.entry.position }
}

/** Una vez anterior que se hizo un ejercicio. */
data class PastSession(val entryId: Long, val workoutId: Long, val name: String, val startedAt: Long)

/** Una serie con el contexto que necesitan las estadísticas. Solo entrenos DONE. */
data class SetRow(
    val setId: Long,
    val workoutId: Long,
    override val workoutExerciseId: Long,
    val exerciseId: Long,
    val startedAt: Long,
    val muscle: Muscle,
    val secondary: List<Muscle>,
    override val weightKg: Double?,
    override val reps: Double?,
    override val timeSec: Int?,
    override val distanceM: Double?,
    override val effort: Int?,
    override val setGroup: Int?,
) : SetValues
