package dev.appgym.ui.settings

import android.content.Intent
import android.content.IntentSender
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.appgym.App
import dev.appgym.data.repo.BackupRepo
import dev.appgym.data.repo.DriveCopy
import dev.appgym.data.repo.DriveError
import dev.appgym.data.repo.DriveException
import dev.appgym.data.repo.DriveGrant
import dev.appgym.data.repo.PreparedRestore
import dev.appgym.data.repo.UserError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val FAILED = "Algo ha fallado. Comprueba el espacio libre y vuelve a intentarlo."

internal class DriveVm(private val app: App) : ViewModel() {
    val state = app.drive.state

    /** Qué se está haciendo; null = libre. */
    var busy by mutableStateOf<String?>(null)
        private set
    var copies by mutableStateOf<List<DriveCopy>?>(null)
        private set
    var listError by mutableStateOf<UserError?>(null)
        private set
    var message by mutableStateOf<Message?>(null)
    /** Pantalla de permiso de Google pendiente de abrir. */
    var consent by mutableStateOf<IntentSender?>(null)
    /** Copia descargada a la que le faltan fotos, a la espera de confirmación. */
    var incomplete by mutableStateOf<PreparedRestore?>(null)
        private set

    private var loading: Job? = null

    fun load() {
        loading?.cancel()
        listError = null
        loading = viewModelScope.launch {
            try {
                copies = app.drive.copies()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DriveVm", "No se pudieron listar las copias", e)
                copies = null
                listError = e as? UserError ?: UserError(FAILED, e)
            }
        }
    }

    fun connect() = run("Conectando") {
        when (val grant = app.drive.connect()) {
            is DriveGrant.NeedsUser -> consent = grant.intent
            is DriveGrant.Token -> load()
        }
    }

    fun finishConnect(data: Intent?) = run("Conectando") {
        app.drive.finishConnect(data)
        load()
    }

    fun uploadNow() = app.drive.uploadNow()

    fun disconnect() = run("Desconectando") {
        loading?.cancel()
        app.drive.disconnect()
        copies = null
        listError = null
    }

    fun delete(copy: DriveCopy) = run("Borrando copia") {
        app.drive.delete(copy)
        load()
    }

    fun restore(copy: DriveCopy) = run("Descargando copia") {
        val prepared = app.drive.prepareRestore(copy)
        if (prepared.missing > 0) incomplete = prepared else finishRestore(prepared)
    }

    fun restoreIncomplete() {
        val prepared = incomplete ?: return
        incomplete = null
        run("Restaurando") { finishRestore(prepared) }
    }

    fun discardIncomplete() {
        if (incomplete == null) return
        incomplete = null
        app.drive.discardRestore()
    }

    override fun onCleared() = discardIncomplete()

    private suspend fun finishRestore(prepared: PreparedRestore) {
        busy = "Restaurando"
        if (app.drive.restore(prepared)) BackupRepo.restart(app)
        else message = Message(
            "No se pudo restaurar",
            "Tus datos no han cambiado. La app se va a reiniciar.",
        ) { BackupRepo.restart(app) }
    }

    /** En el ámbito de la app: restaurar no debe quedarse a medias al cerrar la pantalla. */
    private fun run(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        app.scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DriveVm", label, e)
                if ((e as? DriveException)?.error != DriveError.CANCELED) {
                    message = Message("No se pudo completar", (e as? UserError)?.message ?: FAILED)
                }
            } finally {
                busy = null
            }
        }
    }
}
