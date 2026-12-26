package dev.appgym.timer

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.appgym.app
import kotlinx.coroutines.launch

/** Alarma del resumen semanal, su botón, y arranque del móvil, actualización de la app y cambios de hora. */
class WeekReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        val pending = goAsync()
        app.scope.launch {
            try {
                // El cambio de ajuste ya quita la notificación y la alarma, pero el proceso puede morir antes.
                if (intent.action == ACTION_MUTE) app.settings.update { it.copy(weeklyNotice = false) }
                val due = intent.action == ACTION_DUE || intent.action == Intent.ACTION_BOOT_COMPLETED
                app.weekNotifier.refresh(due)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DUE = "dev.appgym.WEEK_DUE"
        const val ACTION_MUTE = "dev.appgym.WEEK_MUTE"

        fun intent(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, WeekReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
