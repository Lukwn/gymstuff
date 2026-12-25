package dev.appgym.data.export

import dev.appgym.domain.Calc
import dev.appgym.domain.isWork
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Libro con una hoja por tipo de dato; pesos en la unidad del usuario. */
fun writeXlsxHistory(history: History, out: OutputStream) {
    val sheets = listOfNotNull(
        workoutSheet(history),
        setSheet(history),
        exerciseSheet(history),
        history.measures?.let { measureSheet(history) },
        history.notes?.let { noteSheet(history) },
    )
    writeXlsx(out, sheets)
}

private fun local(millis: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())

private fun workoutSheet(h: History): XlsxSheet {
    val columns = listOfNotNull(
        XlsxColumn("Fecha", 17), XlsxColumn("Entreno", 24), XlsxColumn("Rutina", 22), XlsxColumn("Estado", 10),
        XlsxColumn("Duración (min)", 15), XlsxColumn("Ejercicios", 11), XlsxColumn("Series", 9),
        XlsxColumn("Volumen (${h.unit.label})", 15), XlsxColumn("Esfuerzo medio", 16),
        XlsxColumn("Nota", 40, wrap = true).takeIf { h.workoutNotes },
    )
    val rows = h.log.asSequence().map { w ->
        val s = w.session
        val row = listOf(
            local(w.workout.startedAt),
            w.workout.name,
            w.workout.programId?.let(h.programs::get),
            if (w.done) "Hecho" else "En curso",
            w.workout.durationSec?.let { it / 60.0 },
            w.exercises.size,
            s.sets,
            s.volumeKg * h.unit.perKg,
            if (s.effortCount > 0) s.effortSum.toDouble() / s.effortCount else null,
        )
        if (h.workoutNotes) row + w.workout.note else row
    }
    return XlsxSheet("Entrenos", columns, rows)
}

private fun setSheet(h: History): XlsxSheet {
    val unit = h.unit
    val columns = listOfNotNull(
        XlsxColumn("Fecha", 17), XlsxColumn("Entreno", 24), XlsxColumn("Ejercicio", 30), XlsxColumn("Músculo", 16),
        XlsxColumn("Serie", 8), XlsxColumn("Tipo", 14), XlsxColumn("Peso (${unit.label})", 11), XlsxColumn("Reps", 8),
        XlsxColumn("Tiempo (s)", 12), XlsxColumn("Distancia (m)", 14), XlsxColumn("Esfuerzo", 10),
        XlsxColumn("Volumen (${unit.label})", 15), XlsxColumn("1RM estimado (${unit.label})", 20), XlsxColumn("Grupo", 8),
        XlsxColumn("Nota", 40, wrap = true).takeIf { h.workoutNotes },
    )
    val rows = sequence {
        h.log.forEach { w ->
            val date = local(w.workout.startedAt)
            w.exercises.forEach { e ->
                val numbers = e.seriesNumbers()
                e.sets.forEachIndexed { i, set ->
                    val kg = set.weightKg
                    val reps = set.reps
                    // Sin volumen ni 1RM en el calentamiento: sumar la columna cuadra con el total.
                    val work = set.isWork && kg != null && reps != null
                    val row = listOf(
                        date, w.workout.name, e.exercise.name, e.exercise.muscle.label, numbers[i],
                        if (set.isWork) "Trabajo" else "Calentamiento",
                        kg?.let { it * unit.perKg }, reps, set.timeSec, set.distanceM, set.rating?.label,
                        if (work) Calc.volume(kg, reps) * unit.perKg else null,
                        if (work) Calc.oneRepMax(kg!!, reps!!)?.let { it * unit.perKg } else null,
                        set.setGroup,
                    )
                    // La nota del ejercicio en ese entreno va con su primera serie.
                    val note = listOf(if (i == 0) e.entry.note else "", set.note).filter { it.isNotBlank() }.joinToString(" · ")
                    yield(if (h.workoutNotes) row + note else row)
                }
            }
        }
    }
    return XlsxSheet("Series", columns, rows)
}

private fun exerciseSheet(h: History): XlsxSheet {
    val unit = h.unit
    val columns = listOfNotNull(
        XlsxColumn("Ejercicio", 30), XlsxColumn("Músculo", 16), XlsxColumn("Secundarios", 28), XlsxColumn("Equipo", 16),
        XlsxColumn("Entrenos", 10), XlsxColumn("Series", 9), XlsxColumn("Volumen (${unit.label})", 15),
        XlsxColumn("Peso máximo (${unit.label})", 19), XlsxColumn("Reps máximas", 14),
        XlsxColumn("1RM estimado (${unit.label})", 20), XlsxColumn("Última vez", 12),
        XlsxColumn("Nota", 40, wrap = true).takeIf { h.workoutNotes },
    )
    val rows = h.summaries.asSequence().map { s ->
        val row = listOf(
            s.exercise.name,
            s.exercise.muscle.label,
            s.exercise.secondary.joinToString(", ") { it.label },
            s.exercise.equipment.label,
            s.sessions,
            s.series,
            s.volumeKg * unit.perKg,
            s.records.maxWeight?.let { it * unit.perKg },
            s.records.maxReps,
            s.records.oneRepMax?.let { it * unit.perKg },
            s.last,
        )
        if (h.workoutNotes) row + s.exercise.note else row
    }
    return XlsxSheet("Ejercicios", columns, rows)
}

private fun measureSheet(h: History) = XlsxSheet(
    "Medidas",
    listOf(
        XlsxColumn("Fecha", 17), XlsxColumn("Medida", 24), XlsxColumn("Valor", 10), XlsxColumn("Unidad", 9),
        XlsxColumn("Nota", 40, wrap = true),
    ),
    h.measures.orEmpty().asSequence().map {
        listOf(local(it.measuredAt), it.type.label, h.measureValue(it), h.measureUnit(it), it.note)
    },
)

private fun noteSheet(h: History) = XlsxSheet(
    "Notas",
    listOf(XlsxColumn("Actualizada", 17), XlsxColumn("Título", 30, wrap = true), XlsxColumn("Texto", 80, wrap = true)),
    h.notes.orEmpty().asSequence().map { listOf(local(it.updatedAt), it.title, it.text) },
)
