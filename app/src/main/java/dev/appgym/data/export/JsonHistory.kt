package dev.appgym.data.export

import dev.appgym.data.db.Exercise
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.MeasureUnit
import dev.appgym.domain.isWork
import java.io.OutputStream
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream

// Formato gymstuff-historial (docs/ARQUITECTURA.md). Sin valores por defecto: todas las claves salen siempre.

@Serializable
private class Document(
    val format: String, val version: Int, val exportedAt: String, val period: Span, val units: Units,
    val included: Included, val exercises: List<ExerciseData>, val workouts: List<WorkoutData>,
    val measures: List<MeasureData>?, val personalNotes: List<NoteData>?,
)

@Serializable
private class Span(val from: String, val to: String)

@Serializable
private class Units(val weight: String, val distance: String, val time: String, val length: String)

@Serializable
private class Included(val workoutNotes: Boolean, val measures: Boolean, val personalNotes: Boolean)

@Serializable
private class ExerciseData(
    val id: Long, val key: String?, val name: String, val nameEn: String?, val alias: String?, val muscle: String,
    val secondary: List<String>, val equipment: String, val category: String, val note: String?,
)

@Serializable
private class WorkoutData(
    val id: Long, val name: String, val routine: String?, val status: String, val startedAt: String,
    val finishedAt: String?, val durationSec: Long?, val workSets: Int, val volumeKg: Double, val note: String?,
    val exercises: List<EntryData>,
)

@Serializable
private class EntryData(
    val exerciseId: Long, val name: String, val target: String, val superset: Int?, val note: String?, val sets: List<SetData>,
)

@Serializable
private class SetData(
    val weightKg: Double?, val reps: Double?, val timeSec: Int?, val distanceM: Double?, val effort: String?,
    val warmup: Boolean, val group: Int?, val completedAt: String, val note: String?,
)

@Serializable
private class MeasureData(val type: String, val value: Double, val unit: String, val measuredAt: String, val note: String)

@Serializable
private class NoteData(val title: String, val text: String, val updatedAt: String)

@OptIn(ExperimentalSerializationApi::class)
private val json = Json {
    prettyPrint = true
    prettyPrintIndent = " "
}

@OptIn(ExperimentalSerializationApi::class)
fun writeJsonHistory(history: History, out: OutputStream) {
    val notes = history.workoutNotes
    val document = Document(
        format = "gymstuff-historial",
        version = 1,
        exportedAt = iso(history.now),
        period = Span(history.range.from.toString(), history.range.to.toString()),
        units = Units("kg", "m", "s", "cm"),
        included = Included(notes, history.measures != null, history.notes != null),
        exercises = history.exercises.map { it.data(notes) },
        workouts = history.log.map { w ->
            val workout = w.workout
            WorkoutData(
                id = workout.id,
                name = workout.name,
                routine = workout.programId?.let(history.programs::get),
                status = workout.status.name,
                startedAt = iso(workout.startedAt),
                finishedAt = workout.finishedAt?.let(::iso),
                durationSec = workout.durationSec,
                workSets = w.session.sets,
                volumeKg = w.session.volumeKg.toBigDecimal().setScale(2, RoundingMode.HALF_UP).toDouble(),
                note = workout.note.takeIf { notes },
                exercises = w.exercises.map { e ->
                    EntryData(
                        e.exercise.id, e.exercise.name, e.entry.target, e.entry.superset,
                        e.entry.note.takeIf { notes }, e.sets.map { it.data(notes) },
                    )
                },
            )
        },
        measures = history.measures?.map {
            val unit = when (it.type.unit) {
                MeasureUnit.WEIGHT -> "kg"
                MeasureUnit.LENGTH -> "cm"
                MeasureUnit.PERCENT -> "%"
            }
            MeasureData(it.type.name, it.value, unit, iso(it.measuredAt), it.note)
        },
        personalNotes = history.notes?.map { NoteData(it.title, it.text, iso(it.updatedAt)) },
    )
    json.encodeToStream(Document.serializer(), document, out)
}

private fun Exercise.data(notes: Boolean) = ExerciseData(
    id, catalogKey, name, nameEn, alias.ifBlank { null }, muscle.name, secondary.map { it.name }, equipment.name, category.name, note.takeIf { notes },
)

private fun WorkoutSet.data(notes: Boolean) = SetData(
    weightKg, reps, timeSec, distanceM, rating?.name, !isWork, setGroup, iso(completedAt), note.takeIf { notes },
)

private fun iso(millis: Long): String =
    DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
