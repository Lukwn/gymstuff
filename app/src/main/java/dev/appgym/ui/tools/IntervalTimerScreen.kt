package dev.appgym.ui.tools

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.navigation.NavController
import dev.appgym.app
import dev.appgym.domain.Fmt
import dev.appgym.domain.IntervalConfig
import dev.appgym.domain.Phase
import dev.appgym.domain.PhaseKind
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.NumberStepper
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Segments
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.theme.gym
import dev.appgym.ui.week.StatusIcons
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
            InkButton(
                "Empezar",
                onClick = { Session.start(context, config) },
                enabled = config.work > 0 && config.rounds > 0,
                modifier = Modifier.fillMaxWidth().ruleTop(MaterialTheme.colorScheme.outlineVariant)
                    .navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                Column(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 8.dp, bottom = 20.dp)) {
                    BigNumber(Fmt.clock(config.totalSeconds.toLong()))
                    Text("Tiempo total", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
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

/** En marcha ocupa la pantalla entera: el trabajo, en el acento, se distingue de lejos sin leer. */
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
    val gym = MaterialTheme.gym
    val work = at?.phase?.kind == PhaseKind.WORK
    val foreground = if (work) gym.onObi else colors.onBackground
    val wide = LocalConfiguration.current.run { screenWidthDp > screenHeightDp }
    val done = when {
        at == null -> rounds
        at.phase.kind == PhaseKind.PREPARE -> 0
        else -> at.phase.round
    }

    StatusIcons(foreground)
    CompositionLocalProvider(LocalContentColor provides foreground) {
        Column(Modifier.fillMaxSize().background(if (work) gym.obi else colors.background).safeDrawingPadding()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val heading = @Composable {
                    Column {
                        IconButton({ nav.popBackStack() }, Modifier.padding(start = 4.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver")
                        }
                        BigTitle(
                            at?.phase?.kind?.label ?: "Terminado",
                            Modifier.padding(horizontal = Gutter).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                            maxHeight = 72.dp,
                        )
                        Text(
                            if (at != null) "Ronda ${at.phase.round} de $rounds" else "Tiempo total",
                            Modifier.padding(horizontal = Gutter, vertical = 8.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                val clock = @Composable { modifier: Modifier ->
                    BigClock(
                        Fmt.clock(at?.secondsLeft ?: total.toLong()), 260.sp,
                        modifier.padding(horizontal = Gutter, vertical = 8.dp), color = foreground,
                    )
                }
                val progress = @Composable {
                    Column(Modifier.padding(horizontal = Gutter, vertical = 16.dp)) {
                        Segments(done, rounds, color = foreground)
                        if (at != null) Text(
                            "Quedan ${Fmt.clock((total * 1000L - elapsed + 999) / 1000)}",
                            Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                // Con letra grande puede no caber: se desplaza, y los botones siguen a mano.
                val page = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                if (wide) Row(page, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        heading()
                        progress()
                    }
                    clock(Modifier.weight(1f))
                } else Column(page, verticalArrangement = Arrangement.SpaceBetween) {
                    heading()
                    clock(Modifier)
                    progress()
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (at != null) {
                    val pause = @Composable { modifier: Modifier ->
                        GhostButton(
                            if (timing.running) "Pausar" else "Seguir",
                            { if (timing.running) timing.pause() else timing.start() },
                            modifier,
                        )
                    }
                    if (!wide) pause(Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostButton("Terminar", Session::stop, Modifier.weight(1f))
                        if (wide) pause(Modifier.weight(1f))
                        GhostButton("Saltar", Session::skip, Modifier.weight(1f))
                    }
                } else {
                    InkButton("Repetir", { Session.start(context, loadConfig(context)) }, Modifier.fillMaxWidth())
                    GhostButton("Cerrar", Session::stop, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
