package dev.appgym.ui.tools

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay

/** Tiempo transcurrido basado en el reloj del sistema: sobrevive a rotaciones y a salir de la pantalla. */
internal class Timing {
    private var since by mutableStateOf<Long?>(null)

    /** Tiempo acumulado en los tramos anteriores. */
    var before by mutableLongStateOf(0)
        private set

    val running: Boolean get() = since != null

    fun elapsed(): Long = before + (since?.let { SystemClock.elapsedRealtime() - it } ?: 0)

    fun start() {
        if (since == null) since = SystemClock.elapsedRealtime()
    }

    fun pause() {
        before = elapsed()
        since = null
    }

    fun set(millis: Long) {
        before = millis
        if (since != null) since = SystemClock.elapsedRealtime()
    }

    fun reset() {
        since = null
        before = 0
    }
}

/** Un reloj a todo el ancho: [max] de cuerpo y, si las cifras no entran, lo que quepa. */
@Composable
internal fun BigClock(text: String, max: TextUnit, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val measurer = rememberTextMeasurer()
    val base = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum", lineHeight = 0.9.em)
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width = measurer.measure(text, base.copy(fontSize = max), softWrap = false, maxLines = 1).size.width
        // Un 2 % de holgura para el redondeo de la medida.
        val scale = (constraints.maxWidth * 0.98f / width).coerceAtMost(1f)
        Text(text, style = base.copy(fontSize = max * scale), color = color, maxLines = 1, softWrap = false)
    }
}

/** Lectura de [timing] que se refresca mientras corre. */
@Composable
internal fun elapsedOf(timing: Timing, key: Any? = null): State<Long> =
    produceState(timing.elapsed(), timing.running, timing.before, key) {
        value = timing.elapsed()
        while (timing.running) {
            delay(50)
            value = timing.elapsed()
        }
    }

/** Pitido por el canal de alarma y vibración. */
internal object Beeper {
    private var tone: ToneGenerator? = null

    fun beep(context: Context, millis: Int) {
        // ToneGenerator puede fallar si el sistema no tiene audio libre; en ese caso queda la vibración.
        try {
            val generator = tone ?: ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME).also { tone = it }
            generator.startTone(ToneGenerator.TONE_CDMA_PIP, millis)
        } catch (e: RuntimeException) {
            Log.w("Beeper", "Sin tono disponible", e)
        }
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java).vibrate(
            VibrationEffect.createOneShot(millis.toLong(), VibrationEffect.DEFAULT_AMPLITUDE),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
    }
}
