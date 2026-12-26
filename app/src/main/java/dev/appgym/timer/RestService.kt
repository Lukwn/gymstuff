package dev.appgym.timer

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.appgym.app
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Solo mueve la barra de la notificación durante el descanso, y solo con la pantalla encendida. El reloj, la alarma
 * y el aviso de fin no dependen de él: si Android no deja arrancarlo, la barra se queda quieta.
 */
class RestService : Service() {
    private val scope = CoroutineScope(Dispatchers.Main)
    private val screenOn = MutableStateFlow(true)
    private var ticking: Job? = null

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenOn.value = intent.action == Intent.ACTION_SCREEN_ON
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        screenOn.value = getSystemService(PowerManager::class.java).isInteractive
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        ContextCompat.registerReceiver(this, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Reinicio tras morir el proceso: al arrancar, la app ya vuelve a publicar la notificación.
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val current = app.notifier.current()
        try {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, WorkoutNotifier.ID_WORKOUT, current ?: app.notifier.placeholder(), type)
        } catch (e: IllegalStateException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (e: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Desde aquí, y no desde onCreate: parar un servicio que aún no está en primer plano cierra la app.
        running = this
        val endsAt = app.restTimer.state.value?.endsAt ?: 0
        if (current == null || endsAt <= System.currentTimeMillis()) {
            finish(remove = current == null)
        } else if (ticking?.isActive != true) {
            ticking = scope.launch { tickWhileResting() }
        }
        return START_STICKY
    }

    private suspend fun tickWhileResting() {
        while (true) {
            screenOn.first { it }
            if (!app.notifier.tick()) break
            val endsAt = app.restTimer.state.value?.endsAt ?: break
            // Hasta que cambie el segundo que queda.
            delay((endsAt - System.currentTimeMillis()).mod(1000L) + 20)
        }
        finish(remove = false)
    }

    private fun finish(remove: Boolean) {
        running = null
        ticking?.cancel()
        ticking = null
        ServiceCompat.stopForeground(
            this, if (remove) ServiceCompat.STOP_FOREGROUND_REMOVE else ServiceCompat.STOP_FOREGROUND_DETACH,
        )
        stopSelf()
    }

    override fun onDestroy() {
        if (running === this) running = null
        scope.cancel()
        unregisterReceiver(screen)
        super.onDestroy()
    }

    companion object {
        /** El que está en primer plano. */
        private var running: RestService? = null

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, RestService::class.java))
            } catch (e: IllegalStateException) {
                // Android no deja arrancarlo desde segundo plano: la barra se queda quieta.
            } catch (e: SecurityException) {
                // Igual.
            }
        }

        /** Suelta la notificación y para el servicio; con [remove], además la quita. */
        fun release(remove: Boolean) {
            running?.finish(remove)
        }
    }
}
