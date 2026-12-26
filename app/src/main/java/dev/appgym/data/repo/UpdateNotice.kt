package dev.appgym.data.repo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Build
import dev.appgym.App
import dev.appgym.BuildConfig
import dev.appgym.R

/**
 * Notificación para volver a la app tras actualizarse: una app no puede abrirse sola. En Android 18 la reabre el propio
 * sistema y entonces sobra. Con un entreno en marcha basta con la suya, que también abre la app; dos a la vez se agrupan
 * y se silencian.
 */
class UpdateNotice(private val app: App) {
    private val notifications = app.getSystemService(NotificationManager::class.java)
    private var opened = false

    /** La app está abierta: no hace falta, haya salido ya o no. */
    fun dismiss() {
        opened = true
        notifications.cancel(ID_UPDATED)
    }

    suspend fun show() {
        if (!updatedItself() || app.db.workouts().activeId() != null || opened) return
        // Importancia alta para que asome, pero sin sonido ni vibración.
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, "Actualizaciones", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
        // El intent de lanzamiento y no una clase: el icono activo depende del color elegido.
        val open = PendingIntent.getActivity(
            app, 0, app.packageManager.getLaunchIntentForPackage(app.packageName) ?: return,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        notifications.notify(
            ID_UPDATED,
            Notification.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_dumbbell)
                .setContentTitle("gymstuff se ha actualizado")
                .setContentText("Ya tienes la ${BuildConfig.VERSION_NAME}. Toca para abrirla.")
                .setAutoCancel(true)
                .setTimeoutAfter(5 * 60_000L)
                .setContentIntent(open)
                .build(),
        )
    }

    // Con el instalador del sistema ya sale su «Abrir».
    private fun updatedItself(): Boolean = Build.VERSION.SDK_INT >= 31 &&
        app.packageManager.getInstallSourceInfo(app.packageName).installingPackageName == app.packageName

    private companion object {
        const val CHANNEL = "updates"
        const val ID_UPDATED = 2 // El 1 es el del entreno.
    }
}
