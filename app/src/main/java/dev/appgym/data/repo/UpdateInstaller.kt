package dev.appgym.data.repo

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import dev.appgym.App
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Cómo va la instalación. Si acaba bien no llega a saberse: Android cierra la app para cambiarla. */
sealed interface InstallState {
    data object Idle : InstallState
    data object Working : InstallState

    /** Falta que el usuario confirme en [screen], que hay que abrir con la app delante. */
    data class Confirm(val screen: Intent) : InstallState
    data class Failed(val message: String) : InstallState
}

/** Lo que enseñar si Android no instala. [status] es de [PackageInstaller]. */
fun installFailure(status: Int): String = when (status) {
    // También cuando la verificación (Play Protect) no la deja seguir.
    PackageInstaller.STATUS_FAILURE_ABORTED -> "La instalación se ha cancelado."
    PackageInstaller.STATUS_FAILURE_BLOCKED -> "El móvil ha bloqueado la instalación. Revisa sus ajustes de seguridad."
    PackageInstaller.STATUS_FAILURE_CONFLICT -> "Android no deja poner esta versión encima de la que tienes."
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Esta versión no es compatible con tu móvil."
    PackageInstaller.STATUS_FAILURE_INVALID ->
        "Android no reconoce el fichero descargado. Busca otra vez y vuelve a descargarlo."
    PackageInstaller.STATUS_FAILURE_STORAGE -> "No hay espacio libre suficiente para instalar la actualización."
    PackageInstaller.STATUS_FAILURE_TIMEOUT -> "La instalación ha tardado demasiado. Vuelve a intentarlo."
    else -> "No se ha podido instalar la actualización."
}

/** Estado tras un aviso de Android. Los de otras sesiones no cuentan: abandonar una también avisa. */
fun InstallState.after(status: Int, session: Int, current: Int, screen: Intent?): InstallState = when {
    session != current -> this
    status == PackageInstaller.STATUS_SUCCESS -> InstallState.Idle
    status == PackageInstaller.STATUS_PENDING_USER_ACTION && screen != null -> InstallState.Confirm(screen)
    else -> InstallState.Failed(installFailure(status))
}

/**
 * Instala con una sesión de [PackageInstaller]: desde Android 12, una app puede actualizarse a sí misma sin confirmación.
 * El sistema puede pedirla igualmente. En las versiones anteriores abre el instalador de siempre.
 */
class UpdateInstaller(private val app: App) {
    private val installer = app.packageManager.packageInstaller
    private val _state = MutableStateFlow<InstallState>(InstallState.Idle)
    val state = _state.asStateFlow()
    private val mutex = Mutex()
    private var current = NO_SESSION

    /** De una en una: si se cancela a mitad de la copia, la siguiente espera a que se limpie la anterior. */
    suspend fun install(file: File) = mutex.withLock {
        if (_state.value == InstallState.Working) return@withLock
        if (Build.VERSION.SDK_INT < 31) {
            _state.value = InstallState.Confirm(viewIntent(file))
            return@withLock
        }
        _state.value = InstallState.Working
        try {
            // Las que quedaron a medias siguen ocupando sitio hasta que se abandonan.
            val id = withContext(Dispatchers.IO) {
                abandonAll()
                write(file)
            }
            current = id
            withContext(Dispatchers.IO) { installer.openSession(id).use { it.commit(resultSender(id)) } }
        } catch (e: Exception) {
            cancel()
            // Al cancelar, la copia puede fallar porque su sesión ya no existe: eso no es un error.
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "No se pudo instalar", e)
            _state.value = InstallState.Failed(installFailure(PackageInstaller.STATUS_FAILURE))
        }
    }

    /** La pantalla de confirmar ya está abierta, o no se ha podido abrir. */
    fun confirmOpened(opened: Boolean) {
        _state.value = when {
            !opened -> InstallState.Failed("No se ha podido abrir el instalador.")
            // Aquí no avisa de cómo acaba.
            Build.VERSION.SDK_INT < 31 -> InstallState.Idle
            else -> InstallState.Working
        }
    }

    fun forgetFailure() {
        _state.update { if (it is InstallState.Failed) InstallState.Idle else it }
    }

    fun cancel() {
        current = NO_SESSION
        _state.value = InstallState.Idle
        abandonAll()
    }

    fun onResult(intent: Intent) {
        val session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, NO_SESSION)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val screen = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        if (session == current && status != PackageInstaller.STATUS_SUCCESS &&
            status != PackageInstaller.STATUS_PENDING_USER_ACTION
        ) {
            Log.w(TAG, "Instalación fallida ($status): ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        }
        _state.update { it.after(status, session, current, screen) }
    }

    @RequiresApi(31)
    private fun write(file: File): Int {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(file.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("gymstuff.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
        }
        return id
    }

    private fun abandonAll() = installer.mySessions.forEach {
        try {
            installer.abandonSession(it.sessionId)
        } catch (e: RuntimeException) {
            // Ya no existe o ya no se puede parar.
        }
    }

    /** Mutable porque Android añade el resultado; el destino es explícito y no exportado. */
    @RequiresApi(31)
    private fun resultSender(id: Int): IntentSender = PendingIntent.getBroadcast(
        app, id, Intent(app, UpdateReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    ).intentSender

    private fun viewIntent(file: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(
            FileProvider.getUriForFile(app, "${app.packageName}.files", file),
            "application/vnd.android.package-archive",
        )
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private companion object {
        const val TAG = "UpdateInstaller"
        const val NO_SESSION = -1
    }
}
