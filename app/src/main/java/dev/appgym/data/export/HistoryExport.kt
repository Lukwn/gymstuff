package dev.appgym.data.export

import android.net.Uri
import dev.appgym.App
import dev.appgym.data.repo.BackupRepo
import dev.appgym.data.repo.UserError
import dev.appgym.domain.Fmt
import dev.appgym.domain.Period
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class ExportOptions(
    val format: ExportFormat,
    val period: Period,
    val workoutNotes: Boolean,
    val measures: Boolean,
    val notes: Boolean,
)

fun exportFileName(format: ExportFormat, date: LocalDate) = "gymstuff-historial-$date.${format.extension}"

class HistoryExport(private val app: App) {
    /** En la carpeta que puede compartir el FileProvider. */
    suspend fun export(options: ExportOptions): File = withContext(Dispatchers.IO) {
        val history = load(options)
        val file = File(BackupRepo.shareDirectory(app), exportFileName(options.format, history.today))
        file.outputStream().use { options.format.write(history, it) }
        file
    }

    /** En el fichero elegido por el usuario, que solo se toca si la generación ha ido bien. */
    suspend fun saveTo(options: ExportOptions, uri: Uri): Unit = withContext(Dispatchers.IO) {
        val history = load(options)
        val temp = File.createTempFile("historial", ".tmp", app.cacheDir)
        try {
            temp.outputStream().use { options.format.write(history, it) }
            val out = app.contentResolver.openOutputStream(uri, "wt") ?: throw UserError("No se puede escribir en ese fichero.")
            out.use { target -> temp.inputStream().use { it.copyTo(target) } }
        } finally {
            temp.delete()
        }
    }

    /** El Markdown, para el portapapeles. */
    suspend fun text(options: ExportOptions): String = withContext(Dispatchers.IO) {
        markdownHistory(load(options.copy(format = ExportFormat.MARKDOWN)))
    }

    private suspend fun load(options: ExportOptions): History {
        val today = LocalDate.now()
        val range = options.period.range(today)
        val workouts = app.db.workouts().since(range?.let { Fmt.startOfDay(it.from) } ?: Long.MIN_VALUE)
        if (workouts.all { full -> full.unsorted.all { it.unsorted.isEmpty() } }) {
            throw UserError("No hay series que exportar en este periodo.")
        }
        val settings = app.settings.get()
        // El CSV son solo series.
        val extras = options.format != ExportFormat.CSV
        val measures = if (extras && options.measures) {
            app.db.body().measures().first()
                .filter { range == null || Fmt.localDate(it.measuredAt) >= range.from }
                .sortedBy { it.measuredAt }
        } else null
        return History(
            workouts = workouts,
            programs = app.db.programs().all().first().associate { it.program.id to it.program.name },
            period = options.period,
            today = today,
            now = System.currentTimeMillis(),
            unit = settings.weightUnit,
            firstDayOfWeek = settings.firstDayOfWeek,
            workoutNotes = options.workoutNotes,
            measures = measures,
            notes = if (extras && options.notes) app.db.body().notes().first() else null,
        )
    }
}
