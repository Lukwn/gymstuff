package dev.appgym.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Muscle
import dev.appgym.ui.theme.gym
import kotlin.math.ceil

private class Shape(d: String) {
    private val half = parse(d)

    /** El contorno del lado izquierdo, para encuadrar un solo brazo. */
    val halfBounds: Rect = half.getBounds()
    val path = mirrored(half)

    /** Sombra: lo que queda del músculo al desplazarlo hacia la luz. */
    val shade = mirrored(Path().apply {
        op(half, Path().apply { addPath(half, Offset(1.1f, -1.4f)) }, PathOperation.Difference)
    })
}

private class Figure(side: MuscleFigure.Side) {
    val muscles = side.muscles.mapValues { Shape(it.value) }
    val base = joined(side.base)
    val head = joined(side.head)
    val hair = joined(side.hair)
    val limbs = mirrored(parse(side.limbs))
    val lines = mirrored(parse(side.lines))
    val cuts = mirrored(parse(side.cuts))
}

private val front by lazy { Figure(MuscleFigure.front) }
private val back by lazy { Figure(MuscleFigure.back) }

private fun parse(d: String) = PathParser().parsePathString(d).toPath()

private fun flip(half: Path) = Path().apply {
    addPath(half)
    transform(Matrix().apply { translate(100f, 0f); scale(-1f, 1f) })
}

private fun mirrored(half: Path) = Path().apply { addPath(half); addPath(flip(half)) }

/** Como [mirrored], para las piezas que cruzan el eje: sin costura en el centro. */
private fun joined(d: String): Path {
    val half = parse(d)
    return Path().apply { op(half, flip(half), PathOperation.Union) }
}

private class FigureColors(
    val skin: Color,
    val limbs: Color,
    val idle: Color,
    val hair: Color,
    val shade: Color,
    val shadeAmount: Float,
    /** Contorno y separación entre músculos. */
    val line: Color = skin,
)

/** Los de las ilustraciones, iguales en claro y en oscuro: la insignia sale mezclada con ellas en las listas. */
private val badgeColors = FigureColors(
    skin = Color(0xFF6E6E6E),
    limbs = Color(0xFF7C7C7C),
    idle = Color(0xFF919191),
    hair = Color(0xFF3C3C3C),
    shade = Color(0xFF0B0B0B),
    shadeAmount = 0.3f,
    line = Color(0xFF0B0B0B),
)

@Composable
private fun figureColors(): FigureColors {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val idle = lerp(scheme.surfaceVariant, scheme.outline, if (dark) 0.34f else 0.42f)
    return FigureColors(
        skin = scheme.surfaceVariant,
        limbs = lerp(scheme.surfaceVariant, scheme.outline, 0.15f),
        idle = idle,
        hair = lerp(idle, scheme.outline, 0.25f),
        shade = if (dark) scheme.background else scheme.onSurface,
        shadeAmount = if (dark) 0.24f else 0.15f,
    )
}

/** [details]: dedos y cortes finos; sobran al tamaño de la insignia, que lleva las líneas de grosor [badgeLine]. */
private fun DrawScope.figure(f: Figure, c: FigureColors, details: Boolean, badgeLine: Float, fill: (Muscle) -> Color?) {
    fun outline(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val rim = outline(if (details) 1.7f else badgeLine * 1.8f)
    val gap = outline(if (details) 0.72f else badgeLine)
    (listOf(f.base, f.head, f.limbs) + f.muscles.values.map { it.path }).forEach {
        drawPath(it, c.skin)
        drawPath(it, c.line, style = rim)
    }
    f.muscles.forEach { (m, shape) ->
        val color = fill(m) ?: c.idle
        drawPath(shape.path, color)
        drawPath(shape.shade, lerp(color, c.shade, c.shadeAmount))
        drawPath(shape.path, c.line, style = gap)
    }
    drawPath(f.head, c.line, style = if (details) outline(1.4f) else rim)
    drawPath(f.head, c.limbs)
    drawPath(f.limbs, c.limbs)
    drawPath(f.hair, c.hair)
    if (details) {
        drawPath(f.lines, c.skin, style = outline(0.6f))
        drawPath(f.cuts, c.skin, alpha = 0.55f, style = outline(0.5f))
    }
}

/**
 * Dibuja [crop] de la figura una vez y guarda la imagen: son decenas de trazados por muñeco, demasiados para repetirlos al
 * desplazar una lista, y la GPU no siempre suaviza sus bordes.
 */
private fun Modifier.figure(f: Figure, c: FigureColors, crop: Rect, details: Boolean, fill: (Muscle) -> Color?) = drawWithCache {
    val image = ImageBitmap(ceil(size.width).toInt().coerceAtLeast(1), ceil(size.height).toInt().coerceAtLeast(1))
    CanvasDrawScope().draw(this, layoutDirection, Canvas(image), size) {
        val k = size.width / crop.width
        withTransform({
            scale(k, k, Offset.Zero)
            translate(-crop.left, -crop.top)
        }) { figure(f, c, details, badgeLine = crop.width * 0.012f, fill) }
    }
    onDrawBehind { drawImage(image) }
}

private val whole = Rect(0f, 0f, 100f, 200f)

/** Cuerpo de frente y de espaldas. [load]: 0..1 por músculo, en los pasos de `gym.load`; los ausentes quedan en gris. */
@Composable
fun MuscleMap(load: Map<Muscle, Float>, modifier: Modifier = Modifier) {
    val colors = figureColors()
    val steps = MaterialTheme.gym.load
    val worked = load.filterValues { it > 0f }
    val text = worked.entries.sortedByDescending { it.value }.joinToString { it.key.label }
    val description = if (text.isEmpty()) "Sin músculos trabajados" else "Músculos: $text"
    Column(modifier.clearAndSetSemantics { contentDescription = description }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(front, back).forEach { side ->
                Spacer(Modifier.weight(1f).aspectRatio(0.5f).figure(side, colors, whole, details = true) { m ->
                    worked[m]?.let { steps[(ceil(it * steps.size).toInt() - 1).coerceIn(steps.indices)] }
                })
            }
        }
        if (worked.isNotEmpty()) LoadLegend(steps, Modifier.padding(top = 12.dp).align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun LoadLegend(steps: List<Color>, modifier: Modifier) {
    val style = MaterialTheme.typography.labelMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Menos", style = style, color = color)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            steps.forEach { Box(Modifier.size(20.dp, 8.dp).background(it, MaterialTheme.shapes.extraSmall)) }
        }
        Text("Más", style = style, color = color)
    }
}

/**
 * El lado en que se ve [muscle], recortado: [width] × [height] unidades de la figura (que mide 100 × 200) con el músculo
 * a [above] unidades del borde de arriba. [modifier] ha de tener esa misma proporción.
 */
@Composable
fun MuscleCrop(muscle: Muscle, left: Float, width: Float, height: Float, above: Float, modifier: Modifier = Modifier) {
    val side = if (muscle in MuscleFigure.seenFromBack) back else front
    val colors = figureColors()
    val hot = MaterialTheme.gym.obi
    val crop = remember(muscle, left, width, height, above) {
        val top = (side.muscles.getValue(muscle).path.getBounds().center.y - above).coerceIn(0f, 200f - height / 2)
        Rect(left, top, left + width, top + height)
    }
    Spacer(
        modifier.clearAndSetSemantics { contentDescription = muscle.label }
            .figure(side, colors, crop, details = true) { if (it == muscle) hot else null }
    )
}

/** El cuerpo de frente, con [colors] en los músculos que los tengan. */
@Composable
fun FrontMuscles(colors: Map<Muscle, Color>, description: String, modifier: Modifier = Modifier) {
    val base = figureColors()
    Spacer(
        modifier.clearAndSetSemantics { contentDescription = description }
            .figure(front, base, whole, details = true) { colors[it] }
    )
}

/** Insignia de un ejercicio: recorte de la figura centrado en su músculo principal. */
@Composable
fun MuscleBadge(muscle: Muscle, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val side = if (muscle in MuscleFigure.seenFromBack) back else front
    val crop = remember(muscle) {
        val shape = side.muscles.getValue(muscle)
        val arm = muscle in MuscleFigure.arm
        val b = if (arm) shape.halfBounds else shape.path.getBounds()
        val w = (maxOf(b.width, b.height) * 1.22f).coerceIn(if (arm) 32f else 38f, 74f)
        val center = b.center + Offset(if (arm) 4f else 0f, 0f)
        Rect(center, w / 2)
    }
    val hot = MaterialTheme.gym.obi
    Spacer(
        modifier.size(size).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics { contentDescription = muscle.label }
            .figure(side, badgeColors, crop, details = false) { if (it == muscle) hot else null }
    )
}
