package dev.appgym.ui.settings

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import dev.appgym.App
import dev.appgym.data.repo.Backup
import dev.appgym.data.repo.BackupRepo
import dev.appgym.data.repo.CsvExport
import dev.appgym.data.repo.GymUpImporter
import dev.appgym.data.repo.ImportPhase
import dev.appgym.data.repo.ImportProgress
import dev.appgym.data.repo.ImportSummary
import dev.appgym.data.repo.UserError
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class Message(val title: String, val text: String, val onDismiss: () -> Unit = {})

internal class ShareRequest(val file: File, val mime: String)

internal class BackupVm(private val app: App) : ViewModel() {
    /** Qué se está haciendo; null = libre. */
    var busy by mutableStateOf<String?>(null)
        private set
    var backups by mutableStateOf<List<Backup>?>(null)
        private set
    var message by mutableStateOf<Message?>(null)
    var summary by mutableStateOf<ImportSummary?>(null)
    var share by mutableStateOf<ShareRequest?>(null)

    /** Progreso de la importación de GymUp; null si no hay ninguna. */
    var gymUp by mutableStateOf<ImportProgress?>(null)
        private set
    var cancelling by mutableStateOf(false)
        private set

    init {
        app.scope.launch { refresh() }
    }

    private suspend fun refresh() {
        backups = app.backup.list()
    }

    fun create() = run("Creando copia") {
        app.backup.create()
    }

    fun delete(backup: Backup) = run("Borrando copia") {
        app.backup.delete(backup)
    }

    fun share(backup: Backup) = run("Preparando copia") {
        share = ShareRequest(app.backup.shareable(backup.file), "application/zip")
    }

    fun saveTo(uri: Uri) = run("Guardando copia") {
        app.backup.saveTo(uri)
        message = Message("Copia guardada", "Se ha guardado en el fichero elegido.")
    }

    fun restore(backup: Backup) = run("Restaurando") {
        finishRestore(app.backup.restore(backup.file))
    }

    fun restore(uri: Uri) = run("Restaurando") {
        finishRestore(app.backup.restore(uri))
    }

    private fun finishRestore(replaced: Boolean) {
        if (replaced) BackupRepo.restart(app)
        else message = Message(
            "No se pudo restaurar",
            "Tus datos no han cambiado. La app se va a reiniciar.",
        ) { BackupRepo.restart(app) }
    }

    fun exportCsv() = run("Exportando entrenos") {
        share = ShareRequest(CsvExport(app).export(), "text/csv")
    }

    fun importGymUp(uris: List<Uri>) = run("Importando de GymUp") {
        cancelling = false
        gymUp = ImportProgress(1, uris.size, ImportPhase.PREPARING, 0)
        try {
            val result = GymUpImporter(app).import(uris, { cancelling }) { gymUp = it }
            if (result.cancelled && result.files == 0) {
                message = Message("Importación cancelada", "No se ha importado nada.")
            } else {
                summary = result
            }
        } finally {
            gymUp = null
        }
    }

    fun cancelImport() {
        cancelling = true
    }

    /** En el ámbito de la app: restaurar o importar no debe quedarse a medias al cerrar la pantalla. */
    private fun run(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        app.scope.launch {
            try {
                block()
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("BackupVm", label, e)
                message = Message(
                    "No se pudo completar",
                    (e as? UserError)?.message ?: "Algo ha fallado. Comprueba el espacio libre y vuelve a intentarlo.",
                )
            } finally {
                busy = null
            }
        }
    }
}
