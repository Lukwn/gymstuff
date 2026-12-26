package dev.appgym.timer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import dev.appgym.App
import dev.appgym.AppActivity
import dev.appgym.R
import dev.appgym.data.repo.AppSettings
import dev.appgym.ui.components.exerciseBitmap
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Dónde está el entreno activo. [viewed]: es el último ejercicio que se abrió. */
data class WorkoutTarget(val workoutId: Long, val entryId: Long?, val viewed: Boolean)

/**
 * La notificación del entreno en curso, que también es la cuenta atrás y el aviso de fin de descanso. Es una sola
 * porque Android agrupa por su cuenta dos a la vez y silencia el aviso.
 * No depende de ningún servicio: el sistema la conserva y mueve el cronómetro aunque el proceso muera, el contenido
 * cambia al escribir datos o al saltar la alarma del descanso, y al arrancar el proceso se vuelve a publicar.
 * Lo único que necesita [RestService] es que la barra y el texto de la isla avancen durante el descanso ([tick]).
 * Si se descarta, vuelve con el siguiente cambio.
 */
class WorkoutNotifier(private val app: App) {
    private val prefs = app.getSharedPreferences("workout_notice", Context.MODE_PRIVATE)
    private val notifications = NotificationManagerCompat.from(app)
    private val mutex = Mutex()
    private var shown: Notice? = null
    private var shownLook: Any? = null
    private var posted: Notification? = null
    private var dismissed = false
    private var icon: Bitmap? = null
    private var iconLook: Any? = null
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
            combine(
                app.db.workouts().active(), app.restTimer.state, viewed, app.settings.state, app.illustrations.state,
            ) { _, _, _, _, _ -> }.conflate().collect { update() }
        }
    }

    /** Antes de cerrar la base de datos: a partir de aquí no se lee más. */
    suspend fun stop() = mutex.withLock {
        stopped = true
        watching?.cancel()
        remove()
    }

    private fun remove() {
        RestService.release(remove = true)
        notifications.cancel(ID_WORKOUT)
        shown = null
        posted = null
    }

    /** El usuario la ha quitado: no vuelve hasta que cambie lo que enseña. La alarma del descanso sigue avisando. */
    suspend fun dismissed() = mutex.withLock {
        dismissed = true
        posted = null
        RestService.release(remove = true)
    }

    /** La última publicada, para que [RestService] arranque con ella. */
    fun current(): Notification? = posted

    /** La mínima que exige un servicio en primer plano cuando ya no hay nada que enseñar. */
    fun placeholder(): Notification = base(CH_WORKOUT).setContentTitle("Entreno en curso").build()

    /** Avanza la barra y el texto de la isla. false si ya no hay descanso en marcha. */
    suspend fun tick(): Boolean = mutex.withLock {
        val notice = shown
        val now = System.currentTimeMillis()
        if (stopped || dismissed || notice == null || notice.phase != Phase.RESTING || notice.clockAt <= now) {
            return@withLock false
        }
        publish(build(notice, CH_WORKOUT, alert = false, chip = restChip(notice.clockAt, now)))
        true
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
            remove()
            return@withLock
        }
        val workout = full.workout
        val place = placeOf(full.exercises, viewed.value)
        val last = place?.let {
            app.workouts.reference(workout, it.current.entry).first()?.row?.sets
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
        // Lo que cambia la imagen o los colores sin cambiar el texto.
        val night = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val look = listOf(notice.art, settings, night, app.illustrations.state.value.picks)
        if (!alert && notice == shown && (dismissed || look == shownLook)) return@withLock
        if (look != iconLook) {
            icon = notice.art?.let { exerciseBitmap(app, it.exercise, it.entryId, it.weightKg) }
            iconLook = look
        }
        if (notice.phase != Phase.RESTING) {
            RestService.release(remove = false)
            awaitDetached()
        }
        if (publish(build(notice, channel, alert))) {
            shown = notice
            shownLook = look
            dismissed = false
            if (notice.phase == Phase.RESTING) RestService.start(app)
        }
    }

    /**
     * Al soltar la notificación, el servicio hace que Android la vuelva a publicar un poco después tal y como estaba.
     * Hay que esperar a eso: si no, taparía la siguiente y se quedaría en «Descansando».
     */
    private suspend fun awaitDetached() {
        withTimeoutOrNull(1000) {
            while (notifications.activeNotifications.any {
                    it.id == ID_WORKOUT && it.notification.flags and Notification.FLAG_FOREGROUND_SERVICE != 0
                }
            ) delay(20)
        }
    }

    private fun publish(notification: Notification): Boolean =
        post(ID_WORKOUT, notification).also { if (it) posted = notification }

    private fun alertChannel(settings: AppSettings) = when {
        settings.restSound && settings.restVibrate -> CH_SOUND_VIBRATE
        settings.restSound -> CH_SOUND
        settings.restVibrate -> CH_VIBRATE
        else -> CH_SILENT
    }

    private fun build(notice: Notice, channel: String, alert: Boolean, chip: String? = notice.chip): Notification {
        val color = when (notice.phase) {
            Phase.RESTING -> ContextCompat.getColor(app, R.color.rest_running)
            Phase.RESTED -> ContextCompat.getColor(app, R.color.rest_over)
            Phase.TRAINING -> null
        }
        val builder = base(channel)
            .setContentTitle(notice.title)
            .setContentText(notice.text)
            .setSubText(notice.workout.ifEmpty { null })
            .setLargeIcon(icon)
            .setCategory(if (alert) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_WORKOUT)
            .setOngoing(true)
            .setOnlyAlertOnce(!alert)
            .setShowWhen(true)
            .setWhen(notice.clockAt)
            .setUsesChronometer(true)
            .setChronometerCountDown(notice.phase == Phase.RESTING)
            .setShortCriticalText(chip)
            // Live Update en Android 16; las versiones anteriores lo ignoran.
            .setRequestPromotedOngoing(true)
        if (color == null) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(notice.text))
        } else {
            builder.setColor(color).setStyle(bar(notice, color))
            val resting = notice.phase == Phase.RESTING
            builder.addAction(0, "+30 s", WorkoutReceiver.intent(app, WorkoutReceiver.ACTION_ADD))
            builder.addAction(
                0, if (resting) "Saltar" else "Empezar serie",
                WorkoutReceiver.intent(app, WorkoutReceiver.ACTION_SKIP),
            )
            // Solo en la cuenta atrás: en las demás, avisar del descarte arrancaría el proceso y volvería a salir.
            if (resting) builder.setDeleteIntent(WorkoutReceiver.intent(app, WorkoutReceiver.ACTION_DISMISSED))
        }
        return builder.build()
    }

    /** La barra que se vacía; pasado el descanso, llena. Antes de Android 16 queda como una barra normal. */
    private fun bar(notice: Notice, color: Int): NotificationCompat.ProgressStyle {
        val total = (notice.restMs / 1000).toInt().coerceAtLeast(1)
        val left = if (notice.phase == Phase.RESTED) total
        else ((notice.clockAt - System.currentTimeMillis() + 999) / 1000).toInt().coerceIn(0, total)
        return NotificationCompat.ProgressStyle()
            .addProgressSegment(NotificationCompat.ProgressStyle.Segment(total).setColor(color))
            .setStyledByProgress(true)
            .setProgress(left)
    }

    private fun base(channel: String) = NotificationCompat.Builder(app, channel)
        .setSmallIcon(R.drawable.ic_stat_dumbbell)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(
            PendingIntent.getActivity(
                app, 0,
                Intent(app, AppActivity::class.java)
                    .setAction(AppActivity.ACTION_OPEN_WORKOUT)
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

    companion object {
        const val ID_WORKOUT = 1
        private const val CH_WORKOUT = "workout"
        private const val CH_SOUND_VIBRATE = "rest_done_sv"
        private const val CH_SOUND = "rest_done_s"
        private const val CH_VIBRATE = "rest_done_v"
        private const val CH_SILENT = "rest_done_none"
    }
}
