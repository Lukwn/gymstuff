package dev.appgym.data.repo

import dev.appgym.App
import dev.appgym.data.db.WorkoutFull
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.WorkoutStatus
import java.io.File
import java.math.RoundingMode
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Una fila por serie de los entrenos hechos o en curso, en CSV (RFC 4180) con BOM para hojas de cálculo. */
class CsvExport(private val app: App) {
    suspend fun export(): File = withContext(Dispatchers.IO) {
        val workouts = app.db.workouts().all().first().filter { it.workout.status != WorkoutStatus.PLANNED }
        if (workouts.all { full -> full.unsorted.all { it.unsorted.isEmpty() } }) {
            throw UserError("Todavía no hay series que exportar.")
        }
        val file = File(BackupRepo.shareDirectory(app), "gymstuff-entrenos-${LocalDate.now()}.csv")
        file.bufferedWriter(Charsets.UTF_8).use { out ->
            out.write("\uFEFF")
            out.write(line(HEADER))
            workouts.asReversed().forEach { full -> rows(full).forEach { out.write(line(it)) } }
        }
        file
    }

    private fun rows(full: WorkoutFull): List<List<String>> {
        val date = Fmt.date(full.workout.startedAt, "yyyy-MM-dd HH:mm")
        val name = text(full.workout.name)
        return full.exercises.flatMap { exercise ->
            exercise.sets.mapIndexed { i, set ->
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
                    text(set.note),
                    set.setGroup?.toString().orEmpty(),
                )
            }
        }
    }

    private fun number(value: Double?): String =
        value?.toBigDecimal()?.setScale(2, RoundingMode.HALF_UP)?.stripTrailingZeros()?.toPlainString().orEmpty()

    /** Evita que una hoja de cálculo interprete como fórmula un texto escrito por el usuario o importado. */
    private fun text(value: String): String =
        if (value.firstOrNull() in FORMULA_STARTS) "'$value" else value

    private fun line(cells: List<String>): String = cells.joinToString(",", postfix = "\r\n") { cell ->
        if (cell.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) "\"${cell.replace("\"", "\"\"")}\"" else cell
    }

    private companion object {
        val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')
        val HEADER = listOf(
            "fecha", "entreno", "ejercicio", "nº serie", "peso kg", "reps", "tiempo s", "distancia m", "esfuerzo", "nota", "grupo",
        )
    }
}
