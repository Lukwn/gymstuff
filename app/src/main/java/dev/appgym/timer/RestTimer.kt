package dev.appgym.timer

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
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
import dev.appgym.MainActivity
import dev.appgym.R
import dev.appgym.app
import dev.appgym.data.repo.SettingsRepo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Rest(val startedAt: Long, val endsAt: Long, val label: String) {
    val totalMs: Long get() = (endsAt - startedAt).coerceAtLeast(1)
}

/**
 * Cuenta atrás del descanso. No necesita servicio: la hora de fin se guarda y el aviso lo da AlarmManager,
 * así que funciona con la pantalla apagada o con la app cerrada.
 */
class RestTimer(private val context: Context, private val settings: SettingsRepo) {
    private val prefs = context.getSharedPreferences("rest", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = NotificationManagerCompat.from(context)

    private val _state = MutableStateFlow(restore())

    /** null si no hay descanso. Tras acabar queda visible hasta que se descarta o empieza otro. */
    val state: StateFlow<Rest?> = _state.asStateFlow()

    fun start(seconds: Int, label: String) {
        if (seconds <= 0) return stop()
        val now = System.currentTimeMillis()
        apply(Rest(now, now + seconds * 1000L, label))
    }

    fun add(seconds: Int) {
        val rest = _state.value ?: return
        val now = System.currentTimeMillis()
        val ends = maxOf(rest.endsAt, now) + seconds * 1000L
        if (ends <= now) stop() else apply(rest.copy(endsAt = ends))
    }

    fun stop() {
        _state.value = null
        prefs.edit { clear() }
        alarms.cancel(alarmIntent())
        notifications.cancel(ID_RUNNING)
        notifications.cancel(ID_DONE)
    }

    internal fun onAlarm() {
        val rest = _state.value ?: return
        notifications.cancel(ID_RUNNING)
        val s = settings.state.value
        val channel = when {
            s.restSound && s.restVibrate -> CH_SOUND_VIBRATE
            s.restSound -> CH_SOUND
            s.restVibrate -> CH_VIBRATE
            else -> CH_SILENT
        }
        post(
            ID_DONE,
            base(channel)
                .setContentTitle("Descanso terminado")
                .setContentText(rest.label)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setTimeoutAfter(60_000)
                .build(),
        )
    }

    private fun apply(rest: Rest) {
        _state.value = rest
        prefs.edit {
            putLong("start", rest.startedAt)
            putLong("end", rest.endsAt)
            putString("label", rest.label)
        }
        notifications.cancel(ID_DONE)
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, rest.endsAt, alarmIntent())
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, rest.endsAt, alarmIntent())
        post(
            ID_RUNNING,
            base(CH_RUNNING)
                .setContentTitle("Descanso")
                .setContentText(rest.label)
                .setWhen(rest.endsAt)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setTimeoutAfter((rest.endsAt - System.currentTimeMillis()).coerceAtLeast(1))
                .addAction(0, "+30 s", action(ACTION_ADD))
                .addAction(0, "Saltar", action(ACTION_SKIP))
                .build(),
        )
    }

    private fun restore(): Rest? {
        val end = prefs.getLong("end", 0)
        // Con la app cerrada, el propio aviso arranca el proceso justo después de la hora de fin.
        if (end <= System.currentTimeMillis() - GRACE_MS) return null
        return Rest(prefs.getLong("start", 0), end, prefs.getString("label", "").orEmpty())
    }

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_dumbbell)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(
            PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        )

    private fun post(id: Int, n: Notification) {
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) notifications.notify(id, n)
    }

    private fun alarmIntent() = action(ACTION_DONE)

    private fun action(name: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, RestReceiver::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun createChannels() {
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
                NotificationChannel(CH_RUNNING, "Descanso en curso", NotificationManager.IMPORTANCE_LOW),
                alert(CH_SOUND_VIBRATE, "Fin del descanso (sonido y vibración)", withSound = true, vibrate = true),
                alert(CH_SOUND, "Fin del descanso (sonido)", withSound = true, vibrate = false),
                alert(CH_VIBRATE, "Fin del descanso (vibración)", withSound = false, vibrate = true),
                alert(CH_SILENT, "Fin del descanso (silencioso)", withSound = false, vibrate = false),
            )
        )
    }

    companion object {
        const val ACTION_DONE = "dev.appgym.REST_DONE"
        const val ACTION_ADD = "dev.appgym.REST_ADD"
        const val ACTION_SKIP = "dev.appgym.REST_SKIP"
        private const val CH_RUNNING = "rest_running"
        private const val CH_SOUND_VIBRATE = "rest_done_sv"
        private const val CH_SOUND = "rest_done_s"
        private const val CH_VIBRATE = "rest_done_v"
        private const val CH_SILENT = "rest_done_none"
        private const val GRACE_MS = 5 * 60_000L
        private const val ID_RUNNING = 1
        private const val ID_DONE = 2
    }
}

class RestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timer = context.app.restTimer
        when (intent.action) {
            RestTimer.ACTION_DONE -> timer.onAlarm()
            RestTimer.ACTION_ADD -> timer.add(30)
            RestTimer.ACTION_SKIP -> timer.stop()
        }
    }
}
