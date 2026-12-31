package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.app
import dev.appgym.domain.Calc
import dev.appgym.domain.Fmt
import dev.appgym.domain.isWork
import dev.appgym.domain.matchSets
import dev.appgym.domain.otherSideNext
import dev.appgym.domain.perSideText
import dev.appgym.domain.seriesCount
import dev.appgym.domain.workoutKey
import dev.appgym.timer.Rest
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.OneLine
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.rememberPlateLoad
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.theme.gym
import dev.appgym.ui.tools.BigClock
import dev.appgym.ui.week.StatusIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Reloj para cronómetros en pantalla. */
@Composable
fun rememberNow(everyMs: Long = 250): State<Long> = produceState(System.currentTimeMillis(), everyMs) {
    while (true) {
        value = System.currentTimeMillis()
        delay(everyMs)
    }
}

/**
 * Descanso en curso, visible en toda la app: la franja de acento se consume con el tiempo.
 * Al tocarlo se abre a pantalla completa; al llegar a cero cuenta el tiempo de más.
 */
@Composable
fun RestBar(rest: Rest, padBottom: Boolean) {
    val timer = LocalContext.current.app.restTimer
    val now by rememberNow(100)
    val left = rest.endsAt - now
    val done = left <= 0
    val progress = if (done) 0f else (left.toFloat() / rest.totalMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val clock = if (done) "+${Fmt.clock(-left / 1000)}" else Fmt.clock((left + 999) / 1000)
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    var expanded by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxWidth()
            .background(if (done) colors.tertiaryContainer else colors.surfaceContainerLow)
            .ruleTop(colors.outlineVariant)
            .then(if (padBottom) Modifier.navigationBarsPadding() else Modifier)
            .height(64.dp),
    ) {
        // Dos capas idénticas: la de acento se recorta según lo que queda para que el texto siempre tenga contraste.
        BarLayer(
            clock, rest.label, done,
            contentColor = if (done) colors.onTertiaryContainer else colors.onSurface,
            mutedColor = if (done) colors.onTertiaryContainer else colors.onSurfaceVariant,
            onOpen = { expanded = true }, onAdd = timer::add, onStop = timer::stop,
        )
        if (!done && progress > 0f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(right = size.width * progress) { this@drawWithContent.drawContent() }
                    }
                    .background(gym.obi)
                    // Los botones de verdad son los de debajo: aquí solo se repinta.
                    .clearAndSetSemantics {},
            ) {
                BarLayer(
                    clock, rest.label, done = false,
                    contentColor = gym.onObi, mutedColor = gym.onObi,
                    onOpen = { expanded = true }, onAdd = timer::add, onStop = timer::stop,
                )
            }
        }
    }

    if (expanded) RestDialog(
        clock = clock,
        label = rest.label,
        done = done,
        progress = progress,
        onAdd = timer::add,
        onSkip = {
            expanded = false
            timer.stop()
        },
        onDismiss = { expanded = false },
    )
}

@Composable
private fun BarLayer(
    clock: String, label: String, done: Boolean,
    contentColor: Color, mutedColor: Color,
    onOpen: () -> Unit, onAdd: (Int) -> Unit, onStop: () -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            Modifier.fillMaxSize().padding(start = Gutter, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClickLabel = "Ver descanso", onClick = onOpen),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(clock, style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"))
                Text(
                    if (done) "Terminado · $label" else label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!done) {
                TextButton({ onAdd(-15) }) { Text("−15", color = contentColor) }
                TextButton({ onAdd(15) }) { Text("+15", color = contentColor) }
            }
            IconButton(onStop) { Icon(Icons.Outlined.Close, if (done) "Cerrar" else "Saltar descanso") }
        }
    }
}

/** La serie que toca después del descanso. */
private class NextSet(val text: String?, val plates: String?, val place: String)

@Composable
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private fun rememberNextSet(): NextSet? {
    val app = LocalContext.current.app
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val scenes = illustrations()
    val found by remember {
        app.db.workouts().active().flatMapLatest { full ->
            val entry = full?.exercises?.find { it.entry.id == app.notifier.target()?.entryId }
            if (entry == null) flowOf(null) else app.workouts.reference(full.workout, entry.entry).map { entry to it?.row?.sets.orEmpty() }
        }
    }.collectAsStateWithLifecycle(null)
    val (row, before) = found ?: return null
    val unit = settings.weightUnit
    // La misma con la que se abre el editor: la equivalente de la otra vez o, sin ella, la última de hoy.
    val matched = matchSets(row.sets, before)
    val set = matched.pending.firstOrNull() ?: row.sets.lastOrNull()
    val scene = scenes.resolve(row.exercise.id, row.exercise.catalogKey, workoutKey(row.entry.id))?.let { scenes.plates.scenes[it] }
    val load = rememberPlateLoad(scene.takeIf { row.entry.tracks.weight }, set?.weightKg, row.exercise.barKg)
    val planned = Calc.targetSets(row.entry.target)
    val otherSide = matched.otherSideNext(row.sets, row.exercise.unilateral)
    val number = row.sets.seriesCount() + if (otherSide) 0 else 1
    val place = when {
        set?.isWork == false -> "calentamiento"
        planned != null && number <= planned -> "serie $number de $planned"
        else -> "serie $number"
    }
    return NextSet(
        set?.let { Fmt.set(it, unit) },
        load?.takeIf { it.perSide.isNotEmpty() }?.let { "Discos" + (if (scene!!.sides > 1) " por lado" else "") + ": " + perSideText(it.perSide) },
        "${row.exercise.name} · $place" + if (otherSide && row.exercise.unilateral) " · otro lado" else "",
    )
}

/** Pantalla de descanso a lo grande: reloj en tinta y franja de acento que se vacía con el tiempo. */
@Composable
private fun RestDialog(
    clock: String, label: String, done: Boolean, progress: Float,
    onAdd: (Int) -> Unit, onSkip: () -> Unit, onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val next = rememberNextSet()
    val time = @Composable { max: TextUnit -> BigClock(clock, max, Modifier.padding(horizontal = Gutter), color = colors.onBackground) }
    val band = @Composable {
        Column {
            RestBand(next?.text ?: label.ifBlank { "Siguiente serie" }, next?.plates, if (done) 0f else progress)
            Text(
                if (done) "Descanso terminado" else next?.place ?: label,
                Modifier.padding(horizontal = Gutter, vertical = 14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val buttons = @Composable {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("−15 s", { onAdd(-15) }, Modifier.weight(1f), small = true)
                GhostButton("+15 s", { onAdd(15) }, Modifier.weight(1f), small = true)
                GhostButton("Ver series", onDismiss, Modifier.weight(1f), small = true)
            }
            InkButton(if (done) "Cerrar" else "Saltar", onSkip, Modifier.fillMaxWidth())
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        StatusIcons(colors.onBackground)
        CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
            BoxWithConstraints(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
                val low = maxHeight < 520.dp
                Column {
                    Row(
                        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onDismiss) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver") }
                        Text("DESCANSO", style = MaterialTheme.typography.headlineSmall)
                    }
                    if (low) Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { time(150.sp) }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { band(); buttons() }
                    } else {
                        Spacer(Modifier.weight(1f))
                        time(190.sp)
                        Spacer(Modifier.height(24.dp))
                        band()
                        Spacer(Modifier.weight(1f))
                        buttons()
                    }
                }
            }
        }
    }
}

/** Dos capas iguales: la de acento se recorta según lo que queda. */
@Composable
private fun RestBand(text: String, detail: String?, progress: Float) {
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val content = @Composable { color: Color, modifier: Modifier ->
        Column(
            modifier.fillMaxWidth().heightIn(min = 112.dp).padding(horizontal = Gutter, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            OneLine(text, MaterialTheme.typography.displaySmall, color = color, min = 22)
            if (detail != null) Text(detail, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall, color = color)
        }
    }
    Box(Modifier.fillMaxWidth().background(colors.surfaceContainerLow)) {
        content(colors.onSurface, Modifier)
        content(
            gym.onObi,
            Modifier.drawWithContent { clipRect(right = size.width * progress) { this@drawWithContent.drawContent() } }
                .background(gym.obi).clearAndSetSemantics {},
        )
    }
}
