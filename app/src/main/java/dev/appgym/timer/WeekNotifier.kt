package dev.appgym.timer

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.appgym.App
import dev.appgym.AppActivity
import dev.appgym.R
import dev.appgym.data.repo.AppSettings
import dev.appgym.domain.coverReason
import dev.appgym.domain.headline
import dev.appgym.domain.weekStart
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * El aviso del resumen semanal: el primer día de la semana a las 10:00, con una alarma inexacta. Con un entreno en
 * marcha espera a que acabe.
 */
class WeekNotifier(private val app: App) {
    private val notifications = NotificationManagerCompat.from(app)
    private val alarms = app.getSystemService(AlarmManager::class.java)
    private val mutex = Mutex()
    private var watching: Job? = null
    private var stopped = false

    fun createChannel() = notifications.createNotificationChannel(
        NotificationChannel(CHANNEL, "Resumen semanal", NotificationManager.IMPORTANCE_DEFAULT)
    )

    /** Al arrancar el proceso, al cambiar los ajustes que lo mueven y al empezar o acabar un entreno. */
    fun watch() {
        watching = app.scope.launch {
            combine(
                app.settings.flow.map { it.firstDayOfWeek to it.weeklyNotice }.distinctUntilChanged(),
                app.db.workouts().active().map { it != null }.distinctUntilChanged(),
            ) { _, _ -> }.collect { refresh() }
        }
    }

    /** Antes de cerrar la base de datos. */
    suspend fun stop() = mutex.withLock {
        stopped = true
        watching?.cancel()
    }

    fun dismiss() = notifications.cancel(ID_WEEK)

    /** [due]: ha saltado la alarma o ha arrancado el móvil, así que se avisa si ya es la hora. */
    suspend fun refresh(due: Boolean = false): Unit = mutex.withLock {
        if (stopped) return@withLock
        val settings = app.settings.get()
        if (!settings.weeklyNotice) {
            alarms.cancel(alarm())
            app.week.alarm = 0
            app.week.waiting = null
            dismiss()
            return@withLock
        }
        val now = LocalDateTime.now()
        val hour = weekStart(now.toLocalDate(), settings.firstDayOfWeek).atTime(HOUR, 0)
        // Una alarma pasada y sin entregar se perdería al poner la siguiente.
        val missed = app.week.alarm in 1..System.currentTimeMillis()
        if (due || missed || app.week.waiting != null) {
            if (now >= hour) post(settings, now.toLocalDate()) else app.week.waiting = null
        }
        val upcoming = if (now < hour) hour else hour.plusWeeks(1)
        val next = upcoming.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm())
        app.week.alarm = next
    }

    private suspend fun post(settings: AppSettings, today: LocalDate) {
        val start = app.week.lastWeekStart(today, settings.firstDayOfWeek)
        val pending = app.week.seen.value != start && app.week.notified != start
        val summary = if (pending) app.week.summary(start).first() else null
        if (summary == null) {
            app.week.waiting = null
            return
        }
        if (app.db.workouts().activeId() != null) {
            app.week.waiting = start
            return
        }
        app.week.waiting = null
        val permission = Manifest.permission.POST_NOTIFICATIONS
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val text = coverReason(summary)
        val open = PendingIntent.getActivity(
            app, 0,
            Intent(app, AppActivity::class.java)
                .setAction(AppActivity.ACTION_OPEN_WEEK)
                .putExtra(AppActivity.EXTRA_WEEK, start.toEpochDay())
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        notifications.notify(
            ID_WEEK,
            NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_dumbbell)
                .setContentTitle(headline(summary.kind))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(0, "No avisar más", WeekReceiver.intent(app, WeekReceiver.ACTION_MUTE))
                .build(),
        )
        app.week.notified = start
    }

    private fun alarm(): PendingIntent = WeekReceiver.intent(app, WeekReceiver.ACTION_DUE)

    private companion object {
        const val CHANNEL = "weekly"
        const val ID_WEEK = 3 // El 1 es el del entreno y el 2 el de la actualización.
        const val HOUR = 10
    }
}
