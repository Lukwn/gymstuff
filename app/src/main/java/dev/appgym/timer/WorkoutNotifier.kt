package dev.appgym.timer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import dev.appgym.App
import dev.appgym.MainActivity
import dev.appgym.R
import dev.appgym.data.repo.AppSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Dónde está el entreno activo. [viewed]: es el último ejercicio que se abrió. */
data class WorkoutTarget(val workoutId: Long, val entryId: Long?, val viewed: Boolean)

/**
 * La notificación del entreno en curso, que también es la cuenta atrás y el aviso de fin de descanso. Es una sola
 * porque Android agrupa por su cuenta dos a la vez y silencia el aviso.
 * No necesita servicio en primer plano: el sistema conserva la notificación y mueve el cronómetro aunque el proceso
 * muera, y el contenido solo cambia al escribir datos o al saltar la alarma del descanso. Al arrancar el proceso
 * se vuelve a publicar. Si se descarta, vuelve con el siguiente cambio.
 */
class WorkoutNotifier(private val app: App) {
    private val prefs = app.getSharedPreferences("workout_notice", Context.MODE_PRIVATE)
    private val notifications = NotificationManagerCompat.from(app)
    private val mutex = Mutex()
    private var shown: Notice? = null
    private var watching: Job? = null
    private var stopped = false
    private val viewed = MutableStateFlow(prefs.getLong("viewed", 0))

    /** Se guarda: el ejercicio en curso es el último que se abrió, aunque el proceso muera. */
    fun view(entryId: Long) {
        viewed.value = entryId
        prefs.edit { putLong("viewed", entryId) }
    }

    fun watch() {
        watching = app.scope.launch {
            combine(app.db.workouts().active(), app.restTimer.state, viewed, app.settings.state) { _, _, _, _ -> }
                .conflate().collect { update() }
        }
    }

    /** Antes de cerrar la base de datos: a partir de aquí no se lee más. */
    suspend fun stop() = mutex.withLock {
        stopped = true
        watching?.cancel()
        notifications.cancel(ID_WORKOUT)
        shown = null
    }

    suspend fun target(): WorkoutTarget? = mutex.withLock {
        if (stopped) return@withLock null
        val dao = app.db.workouts()
        val full = dao.activeId()?.let { dao.get(it) } ?: return@withLock null
        val entryId = placeOf(full.exercises, viewed.value)?.current?.entry?.id
        WorkoutTarget(full.workout.id, entryId, viewed = entryId == viewed.value)
    }

    /** [restDone]: acaba de saltar la alarma del descanso. */
    suspend fun update(restDone: Boolean = false) = mutex.withLock {
        if (stopped) return@withLock
        val dao = app.db.workouts()
        val full = dao.activeId()?.let { dao.get(it) }
        if (full == null) {
            notifications.cancel(ID_WORKOUT)
            shown = null
            return@withLock
        }
        val workout = full.workout
        val place = placeOf(full.exercises, viewed.value)
        val last = place?.let {
            dao.previous(it.current.exercise.id, workout.id, workout.startedAt, 1).first().firstOrNull()?.sets
        }.orEmpty()
        // get() y no state: con el proceso recién arrancado, state aún tiene los valores por defecto.
        val settings = app.settings.get()
        val notice = noticeOf(
            workout, full.exercises.isNotEmpty(), place, last,
            app.restTimer.state.value, System.currentTimeMillis(), settings.weightUnit,
        )
        // La alarma puede cruzarse con un "+30 s".
        val alert = restDone && notice.phase == Phase.RESTED
        val channel = if (alert) alertChannel(settings) else CH_WORKOUT
        if ((alert || notice != shown) && post(ID_WORKOUT, build(notice, channel, alert))) shown = notice
    }

    private fun alertChannel(settings: AppSettings) = when {
        settings.restSound && settings.restVibrate -> CH_SOUND_VIBRATE
        settings.restSound -> CH_SOUND
        settings.restVibrate -> CH_VIBRATE
        else -> CH_SILENT
    }

    private fun build(notice: Notice, channel: String, alert: Boolean): Notification {
        val builder = base(channel)
            .setContentTitle(notice.title)
            .setContentText(notice.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notice.details))
            .setSubText(notice.workout.ifEmpty { null })
            .setCategory(if (alert) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_WORKOUT)
            .setOngoing(true)
            .setOnlyAlertOnce(!alert)
            .setShowWhen(true)
            .setWhen(notice.clockAt)
            .setUsesChronometer(true)
            .setChronometerCountDown(notice.phase == Phase.RESTING)
            // Live Update en Android 16; las versiones anteriores lo ignoran.
            .setRequestPromotedOngoing(true)
        if (notice.phase == Phase.RESTING) {
            builder.addAction(0, "+30 s", WorkoutReceiver.intent(app, WorkoutReceiver.ACTION_ADD))
            builder.addAction(0, "Saltar", WorkoutReceiver.intent(app, WorkoutReceiver.ACTION_SKIP))
        }
        return builder.build()
    }

    private fun base(channel: String) = NotificationCompat.Builder(app, channel)
        .setSmallIcon(R.drawable.ic_stat_dumbbell)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(
            PendingIntent.getActivity(
                app, 0,
                Intent(app, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_OPEN_WORKOUT)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        )

    /** false si no hay permiso para publicar. */
    private fun post(id: Int, n: Notification): Boolean {
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) notifications.notify(id, n)
        return allowed
    }

    fun createChannels() {
        notifications.deleteNotificationChannel("rest_running") // El del descanso hasta la 0.1.5.
        // El sonido y la vibración de un canal no se pueden cambiar después: de ahí uno por combinación.
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audio = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        fun alert(id: String, name: String, withSound: Boolean, vibrate: Boolean) =
            NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                if (withSound) setSound(sound, audio) else setSound(null, null)
                enableVibration(vibrate)
                if (vibrate) vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 600)
            }
        notifications.createNotificationChannels(
            listOf(
                // Muda, pero de importancia normal: con la baja, Android 16 no la enseña en la pantalla de bloqueo.
                NotificationChannel(CH_WORKOUT, "Entreno en curso", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
                alert(CH_SOUND_VIBRATE, "Fin del descanso (sonido y vibración)", withSound = true, vibrate = true),
                alert(CH_SOUND, "Fin del descanso (sonido)", withSound = true, vibrate = false),
                alert(CH_VIBRATE, "Fin del descanso (vibración)", withSound = false, vibrate = true),
                alert(CH_SILENT, "Fin del descanso (silencioso)", withSound = false, vibrate = false),
            )
        )
    }

    private companion object {
        const val CH_WORKOUT = "workout"
        const val CH_SOUND_VIBRATE = "rest_done_sv"
        const val CH_SOUND = "rest_done_s"
        const val CH_VIBRATE = "rest_done_v"
        const val CH_SILENT = "rest_done_none"
        const val ID_WORKOUT = 1
    }
}
