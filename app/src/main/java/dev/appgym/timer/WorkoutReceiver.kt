package dev.appgym.timer

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.appgym.app
import kotlinx.coroutines.launch

/** Alarma del descanso, botones y descarte de la notificación, arranque del móvil y actualización de la app. */
class WorkoutReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        val pending = goAsync()
        app.scope.launch {
            try {
                if (intent.action == ACTION_DISMISSED) {
                    app.notifier.dismissed()
                } else {
                    when (intent.action) {
                        ACTION_ADD -> app.restTimer.add(30)
                        ACTION_SKIP -> app.restTimer.stop()
                    }
                    // Con BOOT_COMPLETED y MY_PACKAGE_REPLACED basta con esto.
                    app.notifier.update(restDone = intent.action == ACTION_DONE)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_DONE = "dev.appgym.REST_DONE"
        const val ACTION_ADD = "dev.appgym.REST_ADD"
        const val ACTION_SKIP = "dev.appgym.REST_SKIP"
        const val ACTION_DISMISSED = "dev.appgym.REST_DISMISSED"

        fun intent(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, WorkoutReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
