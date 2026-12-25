package dev.appgym.data.export

import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Bucket
import dev.appgym.domain.Equipment
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import dev.appgym.domain.ProgramGoal
import dev.appgym.domain.bucketFor
import dev.appgym.domain.bySeries
import dev.appgym.domain.grouped
import dev.appgym.domain.isWork
import java.io.OutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Entrenos que se detallan; el resto solo cuenta en las tablas. */
const val DETAILED_WORKOUTS = 60

fun writeMarkdownHistory(history: History, out: OutputStream) {
    out.write(markdownHistory(history).toByteArray(Charsets.UTF_8))
    out.flush()
}

/** Resumen para pegar en un chat de IA. */
fun markdownHistory(history: History): String = buildString {
    appendLine("# Historial de entrenos")
    appendLine()
    appendLine(
        "Periodo: ${history.range.from} a ${history.range.to} (${history.period.label}). " +
            "Exportado el ${history.today}."
    )
    reading(history)
    summary(history)
    workouts(history)
    measures(history)
    notes(history)
    routine()
}

private val spaces = Regex("[\\s\\p{Z}\\u0085]+")
private val special = Regex("[\\\\`*_\\[\\]<>|]")

/** Texto del usuario en una línea y sin que Markdown lo interprete. */
private fun md(text: String): String {
    val line = validText(text).replace(spaces, " ").trim().replace(special) { "\\" + it.value }
    return if (line.startsWith("#")) "\\" + line else line
}

private fun StringBuilder.section(title: String) {
    appendLine()
    appendLine("## $title")
    appendLine()
}

private fun StringBuilder.row(cells: List<String>) {
    appendLine(cells.joinToString(" | ", "| ", " |"))
}

private fun StringBuilder.table(headers: List<String>, rows: List<List<String>>) {
    row(headers)
    row(headers.map { "---" })
    rows.forEach { row(it) }
}

private fun StringBuilder.reading(h: History) {
    section("Cómo leer estos datos")
    appendLine("- Pesos en ${h.unit.label}, con coma decimal. `60×10` = peso × repeticiones; `12 reps` = sin peso anotado.")
    appendLine("- La app no sabe si, en los ejercicios con mancuernas, el peso es de una o de las dos.")
    appendLine("- Tiempos en min:s, distancias en m o km, fechas AAAA-MM-DD.")
    appendLine("- `C` delante = calentamiento: no cuenta en series, volumen ni récords.")
    appendLine("- Las series unidas con `+` cuentan como una (normalmente un brazo y luego el otro), aunque el volumen las suma todas.")
    appendLine("- Esfuerzo percibido Bajo, Medio, Alto o Máximo, opcional: si falta es que no se anotó, no que fuera fácil.")
    appendLine("- `SS1` = superserie. `[3x8-10]` = objetivo previsto.")
    appendLine("- 1RM estimado con la fórmula de Epley, solo hasta 15 repeticiones.")
    appendLine("- Series por músculo: 1 al principal y 0,5 a cada secundario.")
    val missing = listOfNotNull(
        "las notas de los entrenos".takeIf { !h.workoutNotes },
        "las medidas corporales".takeIf { h.measures == null },
        "las notas personales".takeIf { h.notes == null },
    )
    if (missing.isNotEmpty()) appendLine("- No se han incluido: ${missing.joinToString(", ")}.")
}

private fun StringBuilder.summary(h: History) {
    val t = h.totals
    val weeks = maxOf(1.0, (ChronoUnit.DAYS.between(h.range.from, h.range.to) + 1) / 7.0)
    section("Resumen")
    appendLine("- Entrenos: ${t.workouts}")
    appendLine("- Entrenos por semana: ${Fmt.num(t.workouts / weeks, 1)}")
    appendLine("- Series: ${t.sets}")
    appendLine("- Volumen: ${Fmt.volume(t.volumeKg, h.unit)}")
    val durations = h.log.filter { it.done }.mapNotNull { it.workout.durationSec }
    if (durations.isNotEmpty()) appendLine("- Duración media: ${Fmt.duration(durations.sum() / durations.size)}")
    t.effort?.let { appendLine("- Esfuerzo medio: ${Fmt.num(it, 1)} (de 2 = Bajo a 5 = Máximo)") }

    if (h.muscles.isNotEmpty()) {
        appendLine()
        table(
            listOf("Músculo", "Series por semana"),
            h.muscles.entries.sortedByDescending { it.value }.map { listOf(it.key.label, Fmt.num(it.value / weeks, 1)) },
        )
    }
    if (t.workouts == 0) return
    val bucket = bucketFor(h.range)
    appendLine()
    table(
        listOf(if (bucket == Bucket.WEEK) "Semana del" else "Mes", "Entrenos", "Series", "Volumen"),
        grouped(h.sessions, h.range, bucket, h.firstDayOfWeek).map { (start, total) ->
            listOf(
                if (bucket == Bucket.WEEK) "$start" else "$start".dropLast(3),
                "${total.workouts}", "${total.sets}", Fmt.volume(total.volumeKg, h.unit),
            )
        },
    )
    if (h.summaries.isEmpty()) return
    appendLine()
    val notes = h.workoutNotes && h.summaries.any { it.exercise.note.isNotBlank() }
    fun oneRepMax(kg: Double) = Fmt.num(kg * h.unit.perKg, 1)
    table(
        listOfNotNull(
            "Ejercicio", "Músculo", "Entrenos", "Series", "Mejor serie", "1RM estimado (primera → última)", "Última vez",
            "Nota".takeIf { notes },
        ),
        h.summaries.map { s ->
            listOfNotNull(
                md(s.exercise.name), s.exercise.muscle.label, "${s.sessions}", "${s.series}",
                s.best?.let { values(it, h) } ?: "—",
                if (s.firstOneRepMax != null && s.lastOneRepMax != null) {
                    "${oneRepMax(s.firstOneRepMax)} → ${oneRepMax(s.lastOneRepMax)}"
                } else "—",
                "${s.last}",
                md(s.exercise.note).takeIf { notes },
            )
        },
    )
}

/** "60×10", "12 reps", "1:30 · 400 m". */
private fun values(s: WorkoutSet, h: History): String {
    val weight = s.weightKg
    val reps = s.reps
    return listOfNotNull(
        when {
            weight != null && reps != null -> "${Fmt.weight(weight, h.unit, withUnit = false)}×${Fmt.num(reps)}"
            weight != null -> Fmt.weight(weight, h.unit)
            reps != null -> "${Fmt.num(reps)} reps"
            else -> null
        },
        s.timeSec?.let { Fmt.clock(it.toLong()) },
        s.distanceM?.let(Fmt::distance),
    ).joinToString(" · ").ifEmpty { "—" }
}

private fun written(s: WorkoutSet, h: History): String = buildString {
    if (!s.isWork) append("C ")
    append(values(s, h))
    s.rating?.let { append(" ${it.label}") }
    if (h.workoutNotes && s.note.isNotBlank()) append(" (${md(s.note)})")
}

private fun StringBuilder.workouts(h: History) {
    section("Entrenos")
    if (h.log.isEmpty()) appendLine("No hay entrenos en este periodo.")
    h.log.asReversed().take(DETAILED_WORKOUTS).forEach { w ->
        val title = listOfNotNull(
            "${w.date}", md(w.workout.name), w.workout.durationSec?.let(Fmt::duration), "en curso".takeIf { !w.done },
        )
        appendLine("### ${title.joinToString(" · ")}")
        appendLine()
        if (h.workoutNotes && w.workout.note.isNotBlank()) {
            appendLine("Nota: ${md(w.workout.note)}")
            appendLine()
        }
        if (w.exercises.isEmpty()) appendLine("Sin series.")
        w.exercises.forEach { e ->
            append("- ${md(e.exercise.name)}")
            if (e.entry.target.isNotBlank()) append(" [${md(e.entry.target)}]")
            e.entry.superset?.let { append(" SS$it") }
            append(": ")
            append(e.sets.bySeries().joinToString("; ") { series -> series.joinToString(" + ") { written(it, h) } })
            if (h.workoutNotes && e.entry.note.isNotBlank()) append(". Nota: ${md(e.entry.note)}")
            appendLine()
        }
        appendLine()
    }
    val rest = h.log.size - DETAILED_WORKOUTS
    if (rest > 0) {
        appendLine(
            if (rest == 1) "Hay 1 entreno anterior que no se detalla; sí cuenta en las tablas."
            else "Hay $rest entrenos anteriores que no se detallan; sí cuentan en las tablas."
        )
    }
}

private fun StringBuilder.measures(h: History) {
    val measures = h.measures ?: return
    section("Medidas corporales")
    if (measures.isEmpty()) {
        appendLine("No hay medidas en este periodo.")
        return
    }
    val notes = measures.any { it.note.isNotBlank() }
    table(
        listOfNotNull("Fecha", "Medida", "Valor", "Nota".takeIf { notes }),
        measures.map {
            val date: LocalDate = Fmt.localDate(it.measuredAt)
            listOfNotNull("$date", it.type.label, "${Fmt.num(h.measureValue(it))} ${h.measureUnit(it)}", md(it.note).takeIf { notes })
        },
    )
}

private fun StringBuilder.notes(h: History) {
    val notes = h.notes ?: return
    section("Notas personales")
    if (notes.isEmpty()) appendLine("No hay notas.")
    notes.forEach { note ->
        val title = md(note.title).let { if (it.isEmpty()) "" else "**$it**: " }
        appendLine("- ${Fmt.localDate(note.updatedAt)} · $title${md(note.text)}")
    }
}

private fun StringBuilder.routine() {
    section("Si se pide una rutina para importar")
    appendLine("La app importa un fichero JSON (Rutinas > menú > Importar rutina). Ejemplo mínimo válido:")
    appendLine()
    appendLine(
        """```json
{"format": "gymstuff-rutina", "version": 1, "routines": [{
  "name": "Torso", "goal": "HYPERTROPHY",
  "days": [{"name": "Día A", "exercises": [
    {"name": "Press de banca con barra", "muscle": "CHEST", "equipment": "BARBELL", "target": "3x8-10", "superset": 1, "rests": {"work": 120}},
    {"name": "Remo con barra", "muscle": "MIDDLE_BACK", "equipment": "BARBELL", "target": "3x8-10", "superset": 1}
  ]}]
}]}
```"""
    )
    appendLine()
    appendLine("- Usa los nombres de ejercicio exactamente como salen arriba, sin las barras `\\` de escape.")
    appendLine("- Si propones uno que no sale, añade siempre `muscle` y `equipment`.")
    appendLine("- Valores de `muscle`: ${Muscle.entries.joinToString(", ") { it.name }}.")
    appendLine("- Valores de `equipment`: ${Equipment.entries.joinToString(", ") { it.name }}.")
    appendLine("- Valores de `goal`: ${ProgramGoal.entries.joinToString(", ") { it.name }}.")
    appendLine("- `target` es \"NxA-B\"; `rests` va en segundos, de 1 a 3600.")
    appendLine("- Superserie: el mismo número en `superset` en ejercicios seguidos.")
    appendLine("- Entrega el resultado como fichero .json o en un único bloque de código, sin comentarios.")
}
