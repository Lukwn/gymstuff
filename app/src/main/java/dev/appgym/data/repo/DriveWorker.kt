package dev.appgym.data.repo

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.appgym.app
import kotlinx.coroutines.CancellationException

private const val MAX_ATTEMPTS = 5

/** Sube la copia, o las fotos pendientes, cuando hay red. */
class DriveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val drive = applicationContext.app.drive
        if (!drive.state.value.connected) return Result.success()
        val photos = inputData.getBoolean(PHOTOS, false)
        // Se conserva entre reintentos.
        val job = id.toString()
        // El de las fotos no toca el estado: un fallo de permiso lo verá la siguiente copia.
        fun report(status: DriveStatus, error: DriveError? = null) {
            if (!photos) drive.report(job, status, error)
        }
        report(DriveStatus.UPLOADING)
        return try {
            if (photos) drive.uploadPhotos() else drive.upload(job)
            Result.success()
        } catch (e: CancellationException) {
            report(DriveStatus.PENDING)
            throw e
        } catch (e: DriveException) {
            Log.w("DriveWorker", "No se pudo subir: ${e.error}", e)
            report(if (e.error.retry) DriveStatus.PENDING else DriveStatus.FAILED, e.error)
            if (e.error.retry) Result.retry() else Result.failure()
        } catch (e: Exception) {
            Log.w("DriveWorker", "No se pudo subir", e)
            val retry = runAttemptCount < MAX_ATTEMPTS - 1
            report(if (retry) DriveStatus.PENDING else DriveStatus.FAILED, DriveError.OTHER)
            if (retry) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val PHOTOS = "photos"
    }
}
