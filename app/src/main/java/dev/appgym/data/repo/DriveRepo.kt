package dev.appgym.data.repo

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import dev.appgym.App
import dev.appgym.BuildConfig
import dev.appgym.domain.CopyRef
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.expiredCopies
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class DriveStatus { IDLE, PENDING, UPLOADING, DONE, FAILED }

/** Sin credenciales: se guarda tal cual. [job] es el trabajo vigente, el único que puede cambiar [status]. */
@Serializable
data class DriveState(
    val connected: Boolean = false,
    val account: String? = null,
    val status: DriveStatus = DriveStatus.IDLE,
    val error: DriveError? = null,
    val lastOk: Long = 0,
    val workoutId: Long = 0,
    val missed: Int = 0,
    val photosPending: Int = 0,
    val job: String = "",
)

data class DriveCopy(val id: String, val createdAt: Long, val size: Long, val manual: Boolean)

class PreparedRestore(val zip: File, val photosDir: File, val missing: Int)

/** Los dos clientes de Google comparten proyecto y verían las mismas copias: la versión de depuración usa otra carpeta. */
private val FOLDER = if (BuildConfig.DEBUG) "gymstuff-debug" else "gymstuff"
private const val PHOTO_FOLDER = "fotos"
private const val KIND = "tipo"
private const val KIND_COPY = "copia"
private const val JOB = "trabajo"
private const val REASON = "motivo"
private const val REASON_MANUAL = "manual"
private const val COPY_WORK = "drive"
private const val PHOTOS_WORK = "drive-photos"
private const val STATE = "state"
private const val TAG = "DriveRepo"

/** Copias en la carpeta del usuario en Google Drive. */
class DriveRepo(private val app: App, private val auth: DriveAuth, private val client: DriveClient) {
    private val prefs = app.getSharedPreferences("drive", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val _state = MutableStateFlow(load())
    val state = _state.asStateFlow()

    // Para que restaurar espere a una subida cancelada que aún no ha parado.
    private val copying = Mutex()
    private val sendingPhotos = Mutex()

    private val restoreFolder: File get() = File(app.cacheDir, "drive-restore")

    private fun load(): DriveState =
        prefs.getString(STATE, null)?.let { runCatching { json.decodeFromString<DriveState>(it) }.getOrNull() } ?: DriveState()

    private fun update(change: (DriveState) -> DriveState) = synchronized(prefs) {
        val next = change(_state.value)
        _state.value = next
        // Con commit: restaurar mata el proceso justo después.
        prefs.edit(commit = true) { putString(STATE, json.encodeToString(next)) }
    }

    /** Lo que dice un trabajo solo cuenta si sigue siendo el vigente. */
    fun report(job: String, status: DriveStatus, error: DriveError? = null) =
        update { if (it.connected && it.job == job) it.copy(status = status, error = error) else it }

    fun workoutFinished(id: Long) {
        if (state.value.connected) enqueueCopy { it.copy(workoutId = id, missed = it.missed + 1) }
    }

    fun uploadNow() {
        if (state.value.connected) enqueueCopy { it.copy(workoutId = 0) }
    }

    private fun enqueueCopy(change: (DriveState) -> DriveState) {
        val request = request(NetworkType.CONNECTED, photos = false)
        update { change(it).copy(status = DriveStatus.PENDING, error = null, job = request.id.toString()) }
        WorkManager.getInstance(app).enqueueUniqueWork(COPY_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    private fun enqueuePhotos() {
        WorkManager.getInstance(app)
            .enqueueUniqueWork(PHOTOS_WORK, ExistingWorkPolicy.REPLACE, request(NetworkType.UNMETERED, photos = true))
    }

    private fun request(network: NetworkType, photos: Boolean) = OneTimeWorkRequestBuilder<DriveWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
        .setInputData(workDataOf(DriveWorker.PHOTOS to photos))
        .build()

    private suspend fun cancelWork() {
        val work = WorkManager.getInstance(app)
        work.cancelUniqueWork(COPY_WORK).await()
        work.cancelUniqueWork(PHOTOS_WORK).await()
    }

    suspend fun upload(job: String): Unit = withContext(Dispatchers.IO) {
        copying.withLock {
            val zip = File(app.cacheDir, "drive-$job.zip")
            try {
                val photos = app.backup.createForDrive(zip)
                val manual = state.value.workoutId == 0L
                val name = "gymstuff-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())}.zip"
                val root = withToken { token ->
                    val root = client.folder(token, FOLDER)
                    // La respuesta de un intento anterior pudo perderse con la copia ya subida.
                    if (client.list(token, root).none { it.isCopy && it.appProperties[JOB] == job }) {
                        val properties = mapOf(KIND to KIND_COPY, JOB to job, REASON to if (manual) REASON_MANUAL else "entreno")
                        client.upload(token, zip, name, "application/zip", root, properties)
                    }
                    root
                }
                update {
                    if (it.connected && it.job == job) {
                        it.copy(status = DriveStatus.DONE, error = null, lastOk = System.currentTimeMillis(), missed = 0)
                    } else it
                }
                optional("No se pudieron limpiar las copias antiguas") { clean(root) }
                optional("No se pudieron comprobar las fotos") {
                    val missing = withToken { missingPhotos(it, root, photos) }
                    update { if (it.connected) it.copy(photosPending = missing.size) else it }
                    if (missing.isNotEmpty() && state.value.connected) enqueuePhotos()
                }
            } finally {
                zip.delete()
            }
        }
    }

    /** La copia ya está subida: lo que falle después no la estropea. */
    private suspend fun optional(message: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, message, e)
        }
    }

    private suspend fun clean(root: String) = withToken { token ->
        val copies = client.list(token, root).filter { it.isCopy }.map { CopyRef(it.id, it.createdAt) }
        expiredCopies(copies, ZoneId.systemDefault()).forEach { client.trash(token, it.id) }
    }

    private suspend fun missingPhotos(token: String, root: String, photos: List<File>): List<File> {
        if (photos.isEmpty()) return emptyList()
        val folder = client.findFolder(token, PHOTO_FOLDER, root) ?: return photos
        val there = client.list(token, folder).mapTo(HashSet()) { it.name to it.size }
        return photos.filter { (it.name to it.length()) !in there }
    }

    /** Las fotos de Drive no se borran nunca: las copias antiguas las necesitan. */
    suspend fun uploadPhotos(): Unit = withContext(Dispatchers.IO) {
        sendingPhotos.withLock {
            withToken { token ->
                val root = client.folder(token, FOLDER)
                val missing = missingPhotos(token, root, app.backup.photoFiles())
                update { if (it.connected) it.copy(photosPending = missing.size) else it }
                if (missing.isEmpty()) return@withToken
                val folder = client.folder(token, PHOTO_FOLDER, root)
                missing.forEachIndexed { i, photo ->
                    if (photo.isFile) client.upload(token, photo, photo.name, "image/jpeg", folder)
                    update { if (it.connected) it.copy(photosPending = missing.size - i - 1) else it }
                }
            }
        }
    }

    suspend fun connect(): DriveGrant {
        val grant = auth.authorize()
        if (grant is DriveGrant.Token) connected()
        return grant
    }

    suspend fun finishConnect(data: Intent?) {
        if (auth.result(data) !is DriveGrant.Token) throw DriveException(DriveError.PERMISSION)
        connected()
    }

    private suspend fun connected() {
        val account = try {
            withToken { client.account(it) }
        } catch (e: DriveException) {
            null
        }
        // Reconectar tras perder el permiso: lo que quedó sin subir sigue pendiente.
        val unsent = state.value.connected && state.value.status.let { it != DriveStatus.IDLE && it != DriveStatus.DONE }
        update { if (it.connected) it.copy(account = account ?: it.account) else DriveState(connected = true, account = account) }
        if (unsent) return enqueueCopy { it }
        cancelWork()
        // Con copias ya en Drive no se sube nada por su cuenta: en un móvil nuevo estaría vacío.
        optional("No se pudo hacer la primera copia") {
            if (copies().isEmpty() && app.db.workouts().headers().first().any { it.status == WorkoutStatus.DONE }) uploadNow()
        }
    }

    /** No borra nada de Drive. */
    suspend fun disconnect() {
        update { DriveState() }
        cancelWork()
    }

    suspend fun copies(): List<DriveCopy> = withToken { token ->
        val root = client.findFolder(token, FOLDER) ?: return@withToken emptyList()
        client.list(token, root).filter { it.isCopy }
            .map { DriveCopy(it.id, it.createdAt, it.size, it.appProperties[REASON] == REASON_MANUAL) }
            .sortedByDescending { it.createdAt }
    }

    suspend fun delete(copy: DriveCopy) = withToken { client.trash(it, copy.id) }

    /** Descarga la copia y las fotos que no están ya en el móvil. */
    suspend fun prepareRestore(copy: DriveCopy): PreparedRestore = withContext(Dispatchers.IO) {
        discardRestore()
        val photosDir = File(restoreFolder, "fotos")
        if (!photosDir.mkdirs()) throw UserError("No hay espacio para preparar la restauración.")
        try {
            val zip = File(restoreFolder, "copia.zip")
            withToken { client.download(it, copy.id, zip) }
            val local = app.backup.photoFiles().associate { it.name to it.length() }
            val needed = app.backup.photosIn(zip).filter { local[it.name] != it.size }
            var missing = 0
            if (needed.isNotEmpty()) withToken { token ->
                val folder = client.findFolder(token, FOLDER)?.let { client.findFolder(token, PHOTO_FOLDER, it) }
                val there = folder?.let { client.list(token, it) }.orEmpty().associateBy { it.name to it.size }
                missing = 0
                needed.forEach { photo ->
                    val file = there[photo.name to photo.size]
                    val target = File(photosDir, photo.name)
                    if (file == null) missing++ else if (!target.isFile) client.download(token, file.id, target)
                }
            }
            PreparedRestore(zip, photosDir, missing)
        } catch (e: Throwable) {
            discardRestore()
            throw e
        }
    }

    fun discardRestore() {
        restoreFolder.deleteRecursively()
    }

    /** Como [BackupRepo.restore]: si devuelve, hay que reiniciar la app. */
    suspend fun restore(prepared: PreparedRestore): Boolean {
        val wasPending = state.value.status.let { it == DriveStatus.PENDING || it == DriveStatus.UPLOADING }
        // Antes de cancelar, para que el trabajo cancelado ya no cuente.
        update { it.copy(job = "") }
        cancelWork()
        var replaced = false
        try {
            copying.withLock { sendingPhotos.withLock { replaced = app.backup.restore(prepared.zip, prepared.photosDir) } }
            // El entreno y lo pendiente eran de los datos anteriores.
            if (replaced) update {
                it.copy(status = DriveStatus.IDLE, error = null, workoutId = 0, missed = 0, photosPending = 0)
            }
            return replaced
        } finally {
            // Si los datos no han cambiado, lo pendiente sigue pendiente.
            if (!replaced && wasPending) enqueueCopy { it }
            discardRestore()
        }
    }

    private suspend fun token(): String = when (val grant = auth.authorize()) {
        is DriveGrant.Token -> grant.value
        is DriveGrant.NeedsUser -> throw DriveException(DriveError.PERMISSION)
    }

    /** Un 401 puede ser solo un token caducado en la caché: se pide otro una vez. */
    private suspend fun <T> withToken(block: suspend (String) -> T): T {
        val token = token()
        return try {
            block(token)
        } catch (e: DriveException) {
            if (!e.unauthorized) throw e
            auth.forget(token)
            block(token())
        }
    }

    private val DriveFile.isCopy: Boolean get() = appProperties[KIND] == KIND_COPY

    private val DriveFile.createdAt: Long get() = runCatching { Instant.parse(createdTime).toEpochMilli() }.getOrDefault(0)
}
