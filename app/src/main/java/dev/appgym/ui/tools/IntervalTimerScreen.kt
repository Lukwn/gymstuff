package dev.appgym.ui.tools

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.navigation.NavController
import dev.appgym.app
import dev.appgym.domain.Fmt
import dev.appgym.domain.IntervalConfig
import dev.appgym.domain.Phase
import dev.appgym.domain.PhaseKind
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.NumberStepper
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Stat
import dev.appgym.ui.workout.KeepScreenOn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class Position(val index: Int, val phase: Phase, val millisLeft: Long) {
    val secondsLeft: Long get() = (millisLeft + 999) / 1000
}

/** null cuando ya se han agotado todas las fases. */
private fun positionAt(phases: List<Phase>, elapsed: Long): Position? {
    var end = 0L
    phases.forEachIndexed { i, phase ->
        end += phase.seconds * 1000L
        if (elapsed < end) return Position(i, phase, end - elapsed)
    }
    return null
}

/** Sesión en marcha, del proceso: los avisos siguen aunque se cambie de pantalla. */
private object Session {
    val timing = Timing()
    var phases by mutableStateOf(emptyList<Phase>())
        private set
    private var watcher: Job? = null

    fun start(context: Context, config: IntervalConfig) {
        val app = context.app
        phases = config.phases()
        timing.reset()
        timing.start()
        watcher?.cancel()
        watcher = app.scope.launch {
            var phase = 0
            var second = 0L
            while (true) {
                val at = positionAt(phases, timing.elapsed()) ?: break
                if (at.index != phase) Beeper.beep(app, 600)
                else if (second != at.secondsLeft && at.secondsLeft <= 3 && timing.running) Beeper.beep(app, 150)
                phase = at.index
                second = at.secondsLeft
                delay(50)
            }
            Beeper.beep(app, 1200)
            timing.pause()
        }
    }

    fun skip() {
        val at = positionAt(phases, timing.elapsed()) ?: return
        timing.set(timing.elapsed() + at.millisLeft)
    }

    fun stop() {
        watcher?.cancel()
        timing.reset()
        phases = emptyList()
    }
}

private fun loadConfig(context: Context): IntervalConfig {
    val prefs = context.getSharedPreferences("intervals", Context.MODE_PRIVATE)
    val base = IntervalConfig()
    return IntervalConfig(
        prefs.getInt("prepare", base.prepare), prefs.getInt("work", base.work),
        prefs.getInt("rest", base.rest), prefs.getInt("rounds", base.rounds),
    )
}

private fun saveConfig(context: Context, config: IntervalConfig) {
    context.getSharedPreferences("intervals", Context.MODE_PRIVATE).edit {
        putInt("prepare", config.prepare)
        putInt("work", config.work)
        putInt("rest", config.rest)
        putInt("rounds", config.rounds)
    }
}

@Composable
fun IntervalTimerScreen(nav: NavController) {
    KeepScreenOn(Session.timing.running)
    if (Session.phases.isEmpty()) Setup(nav) else Running(nav)
}

@Composable
private fun Setup(nav: NavController) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(loadConfig(context)) }
    fun change(new: IntervalConfig) {
        config = new
        saveConfig(context, new)
    }
    Screen(
        "Intervalos",
        onBack = { nav.popBackStack() },
        subtitle = "Tabata y series por tiempo",
        bottomBar = {
            Button(
                onClick = { Session.start(context, config) },
                enabled = config.work > 0 && config.rounds > 0,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
            ) { Text("Empezar") }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Panel { Stat(Fmt.clock(config.totalSeconds.toLong()), "Tiempo total") } }
            item { Setting("Preparación (s)", config.prepare, 5, 0..600) { change(config.copy(prepare = it)) } }
            item { Setting("Trabajo (s)", config.work, 5, 0..3600) { change(config.copy(work = it)) } }
            item { Setting("Descanso (s)", config.rest, 5, 0..3600) { change(config.copy(rest = it)) } }
            item { Setting("Rondas", config.rounds, 1, 0..99) { change(config.copy(rounds = it)) } }
        }
    }
}

@Composable
private fun Setting(label: String, value: Int, step: Int, range: IntRange, onChange: (Int) -> Unit) {
    Panel {
        NumberStepper(
            label, value.toDouble(), step.toDouble(),
            { onChange((it?.toInt() ?: 0).coerceIn(range)) },
            style = MaterialTheme.typography.displaySmall,
        )
    }
}

@Composable
private fun Running(nav: NavController) {
    val context = LocalContext.current
    val timing = Session.timing
    val phases = Session.phases
    val elapsed by elapsedOf(timing, phases)
    val at = positionAt(phases, elapsed)
    val total = phases.sumOf { it.seconds }
    val rounds = phases.last().round
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (at?.phase?.kind) {
        PhaseKind.PREPARE -> colors.secondaryContainer to colors.onSecondaryContainer
        PhaseKind.WORK -> colors.primaryContainer to colors.onPrimaryContainer
        PhaseKind.REST -> colors.tertiaryContainer to colors.onTertiaryContainer
        null -> colors.surfaceContainerHigh to colors.onSurface
    }

    Screen("Intervalos", onBack = { nav.popBackStack() }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).background(background)
                .verticalScroll(rememberScrollState()).padding(Gutter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                at?.phase?.kind?.label ?: "Terminado",
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = foreground,
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(
                Fmt.clock(at?.secondsLeft ?: total.toLong()),
                color = foreground,
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 120.sp, lineHeight = 128.sp),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                if (at != null) "Ronda ${at.phase.round} de $rounds" else "Tiempo total",
                color = foreground,
                style = MaterialTheme.typography.titleLarge,
            )
            if (at != null) Text(
                "Quedan ${Fmt.clock((total * 1000L - elapsed + 999) / 1000)}",
                color = foreground,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (at != null) {
                Button(
                    { if (timing.running) timing.pause() else timing.start() },
                    Modifier.fillMaxWidth().padding(top = 32.dp).heightIn(min = 56.dp),
                ) { Text(if (timing.running) "Pausar" else "Seguir") }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(Session::skip, Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Saltar fase") }
                    GhostButton("Terminar", Session::stop, Modifier.weight(1f).heightIn(min = 48.dp), foreground)
                }
            } else {
                Button(
                    { Session.start(context, loadConfig(context)) },
                    Modifier.fillMaxWidth().padding(top = 32.dp).heightIn(min = 56.dp),
                ) { Text("Repetir") }
                GhostButton("Cerrar", Session::stop, Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp), foreground)
            }
        }
    }
}
