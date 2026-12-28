package dev.appgym.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Fmt
import dev.appgym.ui.theme.gym
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** [x] en milisegundos. */
data class ChartPoint(val x: Long, val y: Double)

/**
 * Evolución de una medida. Tocar o arrastrar muestra el valor del punto más cercano. Con [zone] va a sangre sobre la
 * franja de acento, con la línea en negro: solo para la gráfica principal de una pantalla. [title] solo sale ahí.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    color: Color = MaterialTheme.gym.data,
    zone: Boolean = false,
    title: String? = null,
    format: (Double) -> String = { Fmt.num(it) },
) {
    if (points.isEmpty()) return
    val gym = MaterialTheme.gym
    if (zone) return AccentZone(modifier, PaddingValues(start = Gutter, end = Gutter, top = 14.dp, bottom = 10.dp)) {
        LineChart(points, description, Modifier, height, gym.onObi, title, gym.onObi, gym.onObi.copy(alpha = 0.22f), 4.dp, format)
    }
    LineChart(
        points, description, modifier, height, color, null, MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.outlineVariant, 2.dp, format,
    )
}

@Composable
private fun LineChart(
    points: List<ChartPoint>, description: String, modifier: Modifier, height: Dp, color: Color, title: String?,
    label: Color, grid: Color, thick: Dp, format: (Double) -> String,
) {
    val zone = thick > 2.dp
    val data = remember(points) { points.sortedBy { it.x } }
    var picked by remember(data) { mutableStateOf(data.lastIndex) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = label)
    val (lo, hi, step) = remember(data) { niceRange(data.minOf { it.y }, data.maxOf { it.y }) }

    Column(modifier) {
        val p = data[picked]
        if (!zone) Reading(format(p.y), Fmt.day(p.x))
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val text = MaterialTheme.typography.titleSmall
            Text(title.orEmpty(), Modifier.weight(1f), style = text)
            Text("${format(p.y)} · ${Fmt.day(p.x)}", style = text)
        }
        Canvas(
            Modifier.fillMaxWidth().height(height)
                .semantics { contentDescription = "$description: último valor ${format(data.last().y)}" }
                .pointerInput(data) { detectTapGestures { picked = nearest(data, it.x, size.width.toFloat(), 44.dp.toPx(), 12.dp.toPx()) } }
                .pointerInput(data) {
                    detectHorizontalDragGestures { change, _ ->
                        picked = nearest(data, change.position.x, size.width.toFloat(), 44.dp.toPx(), 12.dp.toPx())
                    }
                }
        ) {
            val left = 44.dp.toPx()
            val right = size.width - 12.dp.toPx()
            val top = 12.dp.toPx()
            val bottom = size.height - 22.dp.toPx()
            val spanX = (data.last().x - data.first().x).coerceAtLeast(1)
            fun pos(c: ChartPoint) = Offset(
                if (data.size == 1) (left + right) / 2 else left + (right - left) * ((c.x - data.first().x).toFloat() / spanX),
                bottom - (bottom - top) * ((c.y - lo) / (hi - lo)).toFloat(),
            )
            axis(measurer, style, grid, lo, hi, step, left, right, top, bottom, format)

            val dots = data.map(::pos)
            val line = Path().apply { dots.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
            val sel = dots[picked]
            drawLine(grid, Offset(sel.x, top), Offset(sel.x, bottom), 1.dp.toPx())
            if (dots.size > 1) drawPath(line, color, style = Stroke(thick.toPx(), join = StrokeJoin.Miter))
            fun square(at: Offset, side: Float) = drawRect(color, Offset(at.x - side / 2, at.y - side / 2), Size(side, side))
            if (!zone && dots.size <= 40) dots.forEach { square(it, 5.dp.toPx()) }
            square(sel, if (zone) 15.dp.toPx() else 11.dp.toPx())

            fun xLabel(c: ChartPoint, anchor: Float) {
                val t = measurer.measure(Fmt.date(c.x, "d MMM yy"), style)
                drawText(t, topLeft = Offset((pos(c).x - t.size.width * anchor).coerceIn(0f, size.width - t.size.width), bottom + 5.dp.toPx()))
            }
            if (data.size == 1) xLabel(data[0], 0.5f) else { xLabel(data.first(), 0f); xLabel(data.last(), 1f) }
        }
    }
}

data class Bar(val label: String, val value: Double, val detail: String = label)

/**
 * Barras por periodo. Tocar una muestra su valor y avisa con [onPick]. Con [bare] van solas, sin eje, rejilla ni lectura:
 * el valor lo enseña quien las pone.
 */
@Composable
fun BarChart(
    bars: List<Bar>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    color: Color = MaterialTheme.gym.data,
    format: (Double) -> String = { Fmt.big(it) },
    bare: Boolean = false,
    onPick: (Int) -> Unit = {},
) {
    if (bars.isEmpty()) return
    val pick by rememberUpdatedState(onPick)
    var picked by remember(bars) { mutableStateOf(bars.lastIndex) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val rest = MaterialTheme.colorScheme.outline
    val max = bars.maxOf { it.value }.coerceAtLeast(1.0)
    val (_, round, step) = remember(bars) { niceRange(0.0, max) }
    // Sin eje no hace falta redondear: la mayor llega arriba.
    val hi = if (bare) max else round
    Column(modifier) {
        if (!bare) Reading(format(bars[picked].value), bars[picked].detail)
        Canvas(
            Modifier.fillMaxWidth().height(height)
                .semantics { contentDescription = "$description: ${bars.joinToString { "${it.detail} ${format(it.value)}" }}" }
                .pointerInput(bars, bare) {
                    detectTapGestures {
                        val left = if (bare) 0f else 44.dp.toPx()
                        picked = ((it.x - left) / ((size.width - left) / bars.size)).toInt().coerceIn(bars.indices)
                        pick(picked)
                    }
                }
        ) {
            val left = if (bare) 0f else 44.dp.toPx()
            val top = if (bare) 0f else 12.dp.toPx()
            val bottom = size.height - 22.dp.toPx()
            if (!bare) axis(measurer, style, grid, 0.0, hi, step, left, size.width, top, bottom, format)
            val gap = 4.dp.toPx()
            val slot = if (bare) (size.width + gap) / bars.size else (size.width - left) / bars.size
            val w = if (bare) slot - gap else (slot * 0.62f).coerceAtMost(32.dp.toPx())
            var labelEnd = -1f
            bars.forEachIndexed { i, b ->
                val h = (bottom - top) * (b.value / hi).toFloat()
                val x = left + slot * i + if (bare) 0f else (slot - w) / 2
                if (h > 0) drawRect(if (i == picked) color else rest, Offset(x, bottom - h), Size(w, h))
                val t = measurer.measure(b.label, style)
                val tx = x + w / 2 - t.size.width / 2
                if (tx > labelEnd + 4.dp.toPx() && tx + t.size.width <= size.width) {
                    drawText(t, topLeft = Offset(tx, bottom + 5.dp.toPx()))
                    labelEnd = tx + t.size.width
                }
            }
        }
    }
}

/** El valor elegido y, en su misma línea base, de cuándo es. */
@Composable
private fun Reading(value: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineLarge)
        Text(
            detail, Modifier.alignByBaseline(),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun DrawScope.axis(
    measurer: TextMeasurer, style: TextStyle, grid: Color, lo: Double, hi: Double, step: Double,
    left: Float, right: Float, top: Float, bottom: Float, format: (Double) -> String,
) {
    var v = lo
    while (v <= hi + step * 0.01) {
        val y = bottom - (bottom - top) * ((v - lo) / (hi - lo)).toFloat()
        drawLine(grid, Offset(left, y), Offset(right, y), 1.dp.toPx())
        val label = if (abs(v) >= 10_000) "${Fmt.num(v / 1000, 0)}k" else format(v).substringBefore(' ')
        val t = measurer.measure(label, style)
        drawText(t, topLeft = Offset(left - t.size.width - 8.dp.toPx(), y - t.size.height / 2f))
        v += step
    }
}

private fun nearest(data: List<ChartPoint>, x: Float, width: Float, left: Float, rightPad: Float): Int {
    val f = ((x - left) / (width - left - rightPad)).coerceIn(0f, 1f)
    val t = data.first().x + ((data.last().x - data.first().x) * f.toDouble()).toLong()
    return data.indices.minBy { abs(data[it].x - t) }
}

/** Límites y paso "redondos" (1, 2, 2,5 o 5 × 10ⁿ) con unas 4 divisiones. */
internal fun niceRange(min: Double, max: Double): Triple<Double, Double, Double> {
    val pad = if (max == min) maxOf(abs(max) * 0.1, 1.0) else 0.0
    val a = if (min >= 0) (min - pad).coerceAtLeast(0.0) else min - pad
    val b = max + pad
    val raw = (b - a) / 4
    val mag = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * mag >= raw - 1e-9 } * mag
    return Triple(floor(a / step + 1e-9) * step, ceil(b / step - 1e-9) * step, step)
}
