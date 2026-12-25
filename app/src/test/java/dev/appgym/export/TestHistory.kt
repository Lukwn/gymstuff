package dev.appgym.export

import dev.appgym.data.db.BodyMeasure
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Note
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExercise
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.data.db.WorkoutFull
import dev.appgym.data.db.WorkoutSet
import dev.appgym.data.export.ExportFormat
import dev.appgym.data.export.History
import dev.appgym.domain.Effort
import dev.appgym.domain.MeasureType
import dev.appgym.domain.Muscle
import dev.appgym.domain.Period
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipInputStream

/** Datos inventados para las pruebas de exportación. */
val TODAY: LocalDate = LocalDate.of(2026, 12, 25)

fun at(date: LocalDate, hour: Int = 18): Long = date.atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Comillas, marcado, separadores, saltos de línea, fórmula, escape de Excel, control, emoji y suplente suelto. */
const val HOSTILE = "\"a\" <script>x</script> & b | c\r\nd\ne =1+1 _x0041_ \u0001 \uD83C\uDFCB \uD800 'z'"

val bench = Exercise(id = 1, catalogKey = "Bench", name = "Press banca", muscle = Muscle.CHEST, secondary = listOf(Muscle.TRICEPS))
val curl = Exercise(id = 2, name = "Curl a una mano", muscle = Muscle.BICEPS)

private var ids = 100L

fun set(
    weight: Double? = 60.0,
    reps: Double? = 10.0,
    effort: Effort? = null,
    group: Int? = null,
    note: String = "",
) = WorkoutSet(
    id = ids++, workoutExerciseId = 0, weightKg = weight, reps = reps, effort = effort?.value, setGroup = group,
    note = note, completedAt = at(TODAY) + ids,
)

fun entry(exercise: Exercise, vararg sets: WorkoutSet, target: String = "", note: String = "", superset: Int? = null): WorkoutExerciseFull {
    val id = ids++
    return WorkoutExerciseFull(
        WorkoutExercise(id = id, workoutId = 0, exerciseId = exercise.id, position = id.toInt(), target = target, note = note, superset = superset),
        exercise,
        sets.map { it.copy(workoutExerciseId = id) },
    )
}

fun workout(
    date: LocalDate,
    vararg entries: WorkoutExerciseFull,
    name: String = "Torso A",
    status: WorkoutStatus = WorkoutStatus.DONE,
    note: String = "",
    minutes: Int? = 65,
): WorkoutFull {
    val start = at(date)
    return WorkoutFull(
        Workout(
            id = ids++, programId = 1, name = name, status = status, startedAt = start,
            finishedAt = minutes?.let { start + it * 60_000L }, note = note,
        ),
        entries.toList(),
    )
}

fun history(
    workouts: List<WorkoutFull>,
    unit: WeightUnit = WeightUnit.KG,
    workoutNotes: Boolean = false,
    measures: List<BodyMeasure>? = null,
    notes: List<Note>? = null,
    period: Period = Period.ALL,
) = History(
    workouts, mapOf(1L to "Rutina"), period, TODAY, at(TODAY), unit, 1, workoutNotes, measures, notes,
)

/** Textos hostiles en todo lo que escribe el usuario. */
fun hostileHistory(included: Boolean = true): History {
    val exercise = curl.copy(name = "=1+1 $HOSTILE", note = "NOTA-EJERCICIO $HOSTILE")
    return history(
        listOf(
            workout(
                TODAY,
                entry(exercise, set(note = "NOTA-SERIE $HOSTILE"), target = HOSTILE, note = "NOTA-ENTRADA $HOSTILE"),
                name = "# $HOSTILE",
                note = "NOTA-ENTRENO $HOSTILE",
            )
        ),
        workoutNotes = included,
        measures = listOf(BodyMeasure(type = MeasureType.WAIST, value = 83.21, measuredAt = at(TODAY), note = "NOTA-MEDIDA $HOSTILE"))
            .takeIf { included },
        notes = listOf(Note(title = "TITULO-NOTA $HOSTILE", text = "NOTA-PERSONAL\n\n## $HOSTILE\n```", updatedAt = at(TODAY)))
            .takeIf { included },
    )
}

fun History.bytes(format: ExportFormat): ByteArray = ByteArrayOutputStream().also { format.write(this, it) }.toByteArray()

fun History.text(format: ExportFormat): String = bytes(format).toString(Charsets.UTF_8)

fun unzip(bytes: ByteArray): Map<String, String> = buildMap {
    ZipInputStream(bytes.inputStream()).use { zip ->
        while (true) {
            val part = zip.nextEntry ?: break
            put(part.name, zip.readBytes().toString(Charsets.UTF_8))
        }
    }
}

/** Todo el texto del fichero; el .xlsx, descomprimido. */
fun History.contents(format: ExportFormat): String =
    if (format == ExportFormat.XLSX) unzip(bytes(format)).values.joinToString("\n") else text(format)
