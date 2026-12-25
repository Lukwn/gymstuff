package dev.appgym.data.export

import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import java.io.OutputStream
import java.math.RoundingMode

/** Una fila por serie de los entrenos hechos o en curso, en CSV (RFC 4180) con BOM para hojas de cálculo. */
fun writeCsvHistory(history: History, stream: OutputStream) {
    val out = stream.bufferedWriter(Charsets.UTF_8)
    out.write("\uFEFF")
    out.write(line(HEADER))
    history.log.forEach { workout ->
        val date = Fmt.date(workout.workout.startedAt, "yyyy-MM-dd HH:mm")
        val name = text(workout.workout.name)
        workout.exercises.forEach { exercise ->
            exercise.sets.forEachIndexed { i, set ->
                out.write(
                    line(
                        listOf(
                            date,
                            name,
                            text(exercise.exercise.name),
                            (i + 1).toString(),
                            number(set.weightKg),
                            number(set.reps),
                            set.timeSec?.toString().orEmpty(),
                            number(set.distanceM),
                            Effort.of(set.effort)?.label.orEmpty(),
                            if (history.workoutNotes) text(set.note) else "",
                            set.setGroup?.toString().orEmpty(),
                        )
                    )
                )
            }
        }
    }
    out.flush()
}

private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')
private val HEADER = listOf(
    "fecha", "entreno", "ejercicio", "nº serie", "peso kg", "reps", "tiempo s", "distancia m", "esfuerzo", "nota", "grupo",
)

private fun number(value: Double?): String =
    value?.toBigDecimal()?.setScale(2, RoundingMode.HALF_UP)?.stripTrailingZeros()?.toPlainString().orEmpty()

/** Evita que una hoja de cálculo interprete como fórmula un texto escrito por el usuario o importado. */
private fun text(value: String): String =
    if (value.firstOrNull() in FORMULA_STARTS) "'$value" else value

private fun line(cells: List<String>): String = cells.joinToString(",", postfix = "\r\n") { cell ->
    if (cell.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) "\"${cell.replace("\"", "\"\"")}\"" else cell
}
