package dev.appgym.ui.tools

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import dev.appgym.app
import dev.appgym.domain.Fmt
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.NumberStepper
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.workout.KeepScreenOn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Estado del proceso: sigue vivo al salir de la pantalla. */
private object Stopwatch {
    val timing = Timing()

    /** Tiempo total en cada vuelta marcada. */
    val laps = mutableStateListOf<Long>()
}

private object Countdown {
    val timing = Timing()
    var seconds by mutableIntStateOf(60)
    private var alarm: Job? = null

    fun start(context: Context) {
        val app = context.app
        if (timing.elapsed() >= seconds * 1000L) timing.reset()
        timing.start()
        alarm?.cancel()
        alarm = app.scope.launch {
            delay(seconds * 1000L - timing.elapsed())
            timing.pause()
            timing.set(seconds * 1000L)
            Beeper.beep(app, 900)
        }
    }

    fun pause() {
        alarm?.cancel()
        timing.pause()
    }

    fun reset() {
        alarm?.cancel()
        timing.reset()
    }

    fun change(value: Int) {
        reset()
        seconds = value.coerceIn(0, 99 * 60 + 59)
    }
}

private enum class Mode(val label: String) { STOPWATCH("Cronómetro"), COUNTDOWN("Cuenta atrás") }

@Composable
fun StopwatchScreen(nav: NavController) {
    var mode by rememberSaveable { mutableStateOf(if (Countdown.timing.running) Mode.COUNTDOWN else Mode.STOPWATCH) }
    KeepScreenOn(Stopwatch.timing.running || Countdown.timing.running)
    Screen(
        "Cronómetro",
        onBack = { nav.popBackStack() },
        bottomBar = { if (mode == Mode.STOPWATCH) StopwatchControls() else CountdownControls() },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item { ChipRow(Mode.entries, { it == mode }, { it.label }, { mode = it }) }
            when (mode) {
                Mode.STOPWATCH -> {
                    item { StopwatchTime() }
                    if (Stopwatch.laps.isNotEmpty()) item { Rule() }
                    itemsIndexed(Stopwatch.laps.asReversed()) { i, total ->
                        val number = Stopwatch.laps.size - i
                        val lap = total - (Stopwatch.laps.getOrNull(number - 2) ?: 0)
                        ListRow(
                            "Vuelta $number",
                            detail = "Total ${tenths(total)}",
                            trailing = { Text(tenths(lap), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum")) },
                        )
                    }
                }
                Mode.COUNTDOWN -> item { CountdownPanel() }
            }
        }
    }
}

/** 61 250 → "1:01,2". */
private fun tenths(millis: Long): String = "${Fmt.clock(millis / 1000)},${millis % 1000 / 100}"

@Composable
private fun Time(text: String, modifier: Modifier = Modifier) {
    BigClock(text, 190.sp, modifier.padding(horizontal = Gutter))
}

/** Las dos acciones, fijas al pie. */
@Composable
private fun Controls(primary: String, onPrimary: () -> Unit, primaryEnabled: Boolean, secondary: String, onSecondary: () -> Unit, secondaryEnabled: Boolean) {
    Row(
        Modifier.fillMaxWidth().ruleTop(MaterialTheme.colorScheme.outlineVariant)
            .navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GhostButton(secondary, onSecondary, Modifier.weight(1f), enabled = secondaryEnabled)
        InkButton(primary, onPrimary, Modifier.weight(1f), enabled = primaryEnabled)
    }
}

@Composable
private fun StopwatchTime() {
    val elapsed by elapsedOf(Stopwatch.timing)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Time(Fmt.clock(elapsed / 1000))
        Text(
            ",${elapsed % 1000 / 100}",
            style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StopwatchControls() {
    val timing = Stopwatch.timing
    val elapsed by elapsedOf(timing)
    Controls(
        primary = if (timing.running) "Parar" else if (elapsed > 0) "Seguir" else "Empezar",
        onPrimary = { if (timing.running) timing.pause() else timing.start() },
        primaryEnabled = true,
        secondary = if (timing.running) "Vuelta" else "Reiniciar",
        onSecondary = {
            if (timing.running) Stopwatch.laps.add(timing.elapsed())
            else {
                timing.reset()
                Stopwatch.laps.clear()
            }
        },
        secondaryEnabled = timing.running || elapsed > 0,
    )
}

@Composable
private fun CountdownControls() {
    val context = LocalContext.current
    val timing = Countdown.timing
    val total = Countdown.seconds
    val elapsed by elapsedOf(timing, total)
    val left = (total * 1000L - elapsed).coerceAtLeast(0)
    Controls(
        primary = if (timing.running) "Parar" else if (elapsed > 0 && left > 0) "Seguir" else "Empezar",
        onPrimary = { if (timing.running) Countdown.pause() else Countdown.start(context) },
        primaryEnabled = total > 0,
        secondary = "Reiniciar",
        onSecondary = Countdown::reset,
        secondaryEnabled = elapsed > 0,
    )
}

@Composable
private fun CountdownPanel() {
    val timing = Countdown.timing
    val total = Countdown.seconds
    val elapsed by elapsedOf(timing, total)
    val left = (total * 1000L - elapsed).coerceAtLeast(0)
    // Redondeo hacia arriba: el cero solo aparece al terminar.
    Time(Fmt.clock((left + 999) / 1000), Modifier.padding(vertical = 40.dp))
    if (!timing.running) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            NumberStepper(
                "Minutos", (total / 60).toDouble(), 1.0,
                { Countdown.change((it?.toInt() ?: 0) * 60 + total % 60) },
                Modifier.weight(1f), MaterialTheme.typography.displaySmall,
            )
            NumberStepper(
                "Segundos", (total % 60).toDouble(), 5.0,
                { Countdown.change(total / 60 * 60 + (it?.toInt() ?: 0).coerceAtMost(59)) },
                Modifier.weight(1f), MaterialTheme.typography.displaySmall,
            )
        }
        ChipRow(listOf(30, 60, 90, 180, 300, 600), { it == total }, { Fmt.clock(it.toLong()) }, Countdown::change)
    }
}
