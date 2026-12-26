package dev.appgym.timer

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import androidx.core.content.edit
import dev.appgym.App
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Rest(val startedAt: Long, val endsAt: Long, val label: String) {
    val totalMs: Long get() = (endsAt - startedAt).coerceAtLeast(1)
}

/**
 * Cuenta atrás del descanso. No necesita servicio: la hora de fin se guarda y el aviso lo da AlarmManager,
 * así que funciona con la pantalla apagada o con la app cerrada. Las notificaciones las pone [WorkoutNotifier].
 */
class RestTimer(private val app: App) {
    private val prefs = app.getSharedPreferences("rest", Context.MODE_PRIVATE)
    private val alarms = app.getSystemService(AlarmManager::class.java)

    private val _state = MutableStateFlow(restore())

    /** null si no hay descanso. Tras acabar queda visible hasta que se descarta o empieza otro. */
    val state: StateFlow<Rest?> = _state.asStateFlow()

    init {
        // Al reiniciar el móvil o forzar el cierre, Android olvida las alarmas.
        _state.value?.takeIf { it.endsAt > System.currentTimeMillis() }?.let { arm(it.endsAt) }
    }

    fun start(seconds: Int, label: String) {
        if (seconds <= 0) return stop()
        val now = System.currentTimeMillis()
        apply(Rest(now, now + seconds * 1000L, label))
    }

    fun add(seconds: Int) {
        val rest = _state.value ?: return
        val now = System.currentTimeMillis()
        val ends = maxOf(rest.endsAt, now) + seconds * 1000L
        // Ya acabado, es un descanso nuevo: la barra vuelve a ir de lleno a vacío.
        val started = if (rest.endsAt <= now) now else rest.startedAt
        if (ends <= now) stop() else apply(rest.copy(startedAt = started, endsAt = ends))
    }

    fun stop() {
        _state.value = null
        // En el acto: al restaurar una copia el proceso se cierra enseguida y el descanso reaparecería.
        prefs.edit(commit = true) { clear() }
        alarms.cancel(alarmIntent())
    }

    private fun apply(rest: Rest) {
        _state.value = rest
        prefs.edit {
            putLong("start", rest.startedAt)
            putLong("end", rest.endsAt)
            putString("label", rest.label)
        }
        arm(rest.endsAt)
    }

    private fun arm(endsAt: Long) {
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, alarmIntent())
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, alarmIntent())
    }

    private fun restore(): Rest? {
        val end = prefs.getLong("end", 0)
        // Con la app cerrada, el propio aviso arranca el proceso justo después de la hora de fin.
        if (end <= System.currentTimeMillis() - GRACE_MS) return null
        return Rest(prefs.getLong("start", 0), end, prefs.getString("label", "").orEmpty())
    }

    private fun alarmIntent() = WorkoutReceiver.intent(app, WorkoutReceiver.ACTION_DONE)

    private companion object {
        const val GRACE_MS = 5 * 60_000L
    }
}
