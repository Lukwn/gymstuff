package dev.appgym.ui.figure

import android.graphics.SurfaceTexture
import android.provider.Settings
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.app
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import dev.appgym.domain.Physique
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.theme.gym

/** Grises de la figura: [skin], manos, pies y articulaciones; [idle], músculos sin trabajar. */
internal class FigureGrays(val skin: Color, val idle: Color) {
    companion object {
        val onAccent = FigureGrays(Color(0xFFE2E2E2), Color(0xFF8E8E8E))
        val onDark = FigureGrays(Color(0xFFB4B4B4), Color(0xFF6C6C6C))
        val onLight = FigureGrays(Color(0xFFD2D2D2), Color(0xFFA2A2A2))
        val still = FigureGrays(Color(0xFF7A7A7A), Color(0xFF6A6A6A))

        @Composable
        fun onPage() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) onDark else onLight
    }
}

/** La figura elegida en la encuesta o en Ajustes. */
@Composable
internal fun physique(): Physique {
    val settings by LocalContext.current.app.settings.state.collectAsStateWithLifecycle()
    return settings.physique ?: Physique.MAN
}

/** Color de cada músculo según sus series frente al que más tiene. */
@Composable
internal fun loadColors(sets: Map<Muscle, Double>): Map<Muscle, Color> {
    val steps = MaterialTheme.gym.load
    return remember(sets, steps) {
        val max = sets.values.maxOrNull() ?: 0.0
        sets.filterValues { it > 0 }.mapValues { steps[loadStep(it.value, max)] }
    }
}

private fun describe(muscles: Collection<Muscle>) =
    if (muscles.isEmpty()) "Sin músculos trabajados" else "Músculos: " + muscles.joinToString { it.label }

/**
 * Las series por músculo sobre una franja de acento, de borde a borde: la figura gira sola y se puede arrastrar.
 * [both] la enseña siempre por delante y por detrás.
 */
@Composable
fun MuscleZone(
    sets: Map<Muscle, Double>, modifier: Modifier = Modifier, height: Dp = 300.dp, both: Boolean = false, legend: Boolean = true,
) {
    val colors = loadColors(sets)
    val cameras = remember(sets, both) { Framing.of(sets, both) }
    Column(modifier.fillMaxWidth()) {
        SpinningFigure(
            FigureLook(physique(), cameras, colors, FigureGrays.onAccent.skin, FigureGrays.onAccent.idle),
            describe(sets.filterValues { it > 0 }.entries.sortedByDescending { it.value }.map { it.key }),
            Modifier.fillMaxWidth().height(height).background(MaterialTheme.gym.obi),
        )
        if (legend && colors.isNotEmpty()) LoadLegend(Modifier.padding(horizontal = Gutter).padding(top = 14.dp))
    }
}

/** Los músculos de un ejercicio sobre el fondo de la página: en rojo el principal y en amarillo los secundarios. */
@Composable
fun MuscleRoles(main: Muscle, secondary: List<Muscle>, modifier: Modifier = Modifier, height: Dp = 280.dp) {
    val steps = MaterialTheme.gym.load
    val grays = FigureGrays.onPage()
    val others = secondary.filter { it != main }
    val colors = others.associateWith { steps[1] } + (main to steps[3])
    val cameras = remember(main, others) { Framing.of(others.associateWith { 1.0 } + (main to 2.0)) }
    Column(modifier.fillMaxWidth()) {
        SpinningFigure(
            FigureLook(physique(), cameras, colors, grays.skin, grays.idle, outline = 1.1f),
            "Principal: ${main.label}" + if (others.isEmpty()) "" else ". Secundarios: " + others.joinToString { it.label },
            Modifier.fillMaxWidth().height(height),
        )
        Legend(
            listOfNotNull(steps[3] to "Principal", (steps[1] to "Secundario").takeIf { others.isNotEmpty() }),
            Modifier.padding(horizontal = Gutter).padding(top = 14.dp),
        )
    }
}

/** Series de cada músculo, de más a menos, con el mismo color que en la figura. */
@Composable
fun MuscleBars(sets: Map<Muscle, Double>, modifier: Modifier = Modifier, limit: Int = Int.MAX_VALUE) {
    val sorted = remember(sets, limit) { sets.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(limit) }
    val max = sorted.firstOrNull()?.value ?: return
    val colors = loadColors(sets)
    Column(modifier.fillMaxWidth().padding(horizontal = Gutter)) {
        sorted.forEach { (muscle, value) ->
            LoadBar(muscle.label, Fmt.num(value, 1), (value / max).toFloat(), colors.getValue(muscle))
        }
    }
}

/** Una fila con su cifra y la barra debajo. */
@Composable
fun LoadBar(label: String, value: String, fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(top = 10.dp).semantics(mergeDescendants = true) {}) {
        Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.bodyMedium)
            Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineSmall)
        }
        Box(Modifier.fillMaxWidth().height(5.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(5.dp).background(color))
        }
    }
}

@Composable
fun LoadLegend(modifier: Modifier = Modifier) {
    Legend(MaterialTheme.gym.load.mapIndexed { i, color -> color to listOf("Menos series", "", "", "Más series")[i] }, modifier)
}

@Composable
private fun Legend(entries: List<Pair<Color, String>>, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        entries.forEachIndexed { i, (color, text) ->
            Column(Modifier.weight(1f)) {
                Spacer(Modifier.fillMaxWidth().height(8.dp).background(color))
                Text(
                    text, Modifier.fillMaxWidth().padding(top = 5.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    softWrap = false, textAlign = if (i > 0 && i == entries.lastIndex && entries.size > 2) TextAlign.End else TextAlign.Start,
                )
            }
        }
    }
}

/** Radianes por dp de arrastre. */
private const val DRAG = 0.011f

/** La figura viva. El fondo lo pone [modifier]; ella es transparente. */
@Composable
internal fun SpinningFigure(look: FigureLook, description: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val calm = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val pair = look.cameras.size > 1
    val figure = remember(density, look.cameras) { LiveFigure(density, calm, pair) }
    var onScreen by remember { mutableStateOf(true) }
    var resumed by remember { mutableStateOf(false) }

    LaunchedEffect(figure, look) {
        figure.show(look)
        FigureEngine.invalidate()
    }
    LaunchedEffect(figure, onScreen, resumed) {
        figure.visible(onScreen && resumed)
        FigureEngine.invalidate()
    }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    Box(
        modifier.clipToBounds()
            .onGloballyPositioned { onScreen = it.boundsInWindow() != Rect.Zero && !it.boundsInWindow().isEmpty }
            .draggable(
                rememberDraggableState {
                    figure.drag(it / density * DRAG)
                    FigureEngine.invalidate()
                },
                Orientation.Horizontal,
                onDragStopped = {
                    figure.release(it / density * DRAG)
                    FigureEngine.invalidate()
                },
            )
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val listener = remember { FigureSurface(context.app) }
        listener.figure = figure
        AndroidView(
            factory = { TextureView(it).apply { isOpaque = false; surfaceTextureListener = listener } },
            modifier = Modifier.fillMaxSize(),
            update = { listener.sync() },
        )
    }
}

private class FigureSurface(private val app: android.content.Context) : TextureView.SurfaceTextureListener {
    var figure: LiveFigure? = null
    private var attached: LiveFigure? = null
    private var texture: SurfaceTexture? = null
    private var width = 0
    private var height = 0

    /** Si la figura es otra, la superficie pasa a ella. */
    fun sync() {
        val now = figure ?: return
        val target = texture ?: return
        if (now === attached) return
        attached = now
        now.refresh()
        FigureEngine.attach(app, target, now, width, height)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, w: Int, h: Int) {
        texture = surface
        width = w
        height = h
        attached = null
        sync()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, w: Int, h: Int) = onSurfaceTextureAvailable(surface, w, h)

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        texture = null
        attached = null
        FigureEngine.detach(surface)
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
}

/** La figura quieta, como una imagen más. Sirve en listas y en lo que se comparte. */
@Composable
internal fun StillFigure(look: FigureLook, description: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    BoxWithConstraints(modifier.then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })) {
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        if (width <= 0 || height <= 0) return@BoxWithConstraints
        val image by produceState(FigureEngine.cached(look, width, height), look, width, height) {
            value = FigureEngine.cached(look, width, height) ?: FigureEngine.image(context.app, look, width, height, density)
        }
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
    }
}

/** Insignia de un ejercicio sin ilustración: su músculo principal, de cerca y en el acento. */
@Composable
fun MuscleBadge(muscle: Muscle, modifier: Modifier = Modifier, size: Dp = 48.dp, onObi: Boolean = false) {
    val gym = MaterialTheme.gym
    StillFigure(
        FigureLook(
            physique(), listOf(Framing.closeUp(muscle)),
            mapOf(muscle to if (onObi) gym.load[3] else gym.obi),
            skin = if (onObi) FigureGrays.onAccent.skin else Color(0xFF8A8A8A),
            idle = if (onObi) FigureGrays.onAccent.idle else Color(0xFF626262),
            line = 0.6f, outline = 0.8f,
        ),
        muscle.label,
        modifier.size(size).background(if (onObi) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}
