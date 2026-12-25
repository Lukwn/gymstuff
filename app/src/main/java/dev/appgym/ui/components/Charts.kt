package dev.appgym.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** [x] en milisegundos. */
data class ChartPoint(val x: Long, val y: Double)

/** Evolución de una medida. Tocar o arrastrar muestra el valor del punto más cercano. */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    format: (Double) -> String = { Fmt.num(it) },
) {
    if (points.isEmpty()) return
    val data = remember(points) { points.sortedBy { it.x } }
    var picked by remember(data) { mutableStateOf(data.lastIndex) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val (lo, hi, step) = remember(data) { niceRange(data.minOf { it.y }, data.maxOf { it.y }) }

    Column(modifier) {
        val p = data[picked]
        Text(
            "${format(p.y)}  ·  ${Fmt.day(p.x)}",
            style = MaterialTheme.typography.labelLarge,
        )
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
            if (dots.size > 1) {
                val area = Path().apply { addPath(line); lineTo(dots.last().x, bottom); lineTo(dots.first().x, bottom); close() }
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)), top, bottom))
                drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            val sel = dots[picked]
            drawLine(color.copy(alpha = 0.4f), Offset(sel.x, top), Offset(sel.x, bottom), 1.dp.toPx())
            if (dots.size <= 40) dots.forEach { drawCircle(color, 3.dp.toPx(), it) }
            drawCircle(surface, 7.dp.toPx(), sel)
            drawCircle(color, 5.dp.toPx(), sel)

            fun xLabel(c: ChartPoint, anchor: Float) {
                val t = measurer.measure(Fmt.date(c.x, "d MMM yy"), style)
                drawText(t, topLeft = Offset((pos(c).x - t.size.width * anchor).coerceIn(0f, size.width - t.size.width), bottom + 5.dp.toPx()))
            }
            if (data.size == 1) xLabel(data[0], 0.5f) else { xLabel(data.first(), 0f); xLabel(data.last(), 1f) }
        }
    }
}

data class Bar(val label: String, val value: Double, val detail: String = label)

/** Barras por periodo. Tocar una muestra su valor. */
@Composable
fun BarChart(
    bars: List<Bar>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    format: (Double) -> String = { Fmt.big(it) },
) {
    if (bars.isEmpty()) return
    var picked by remember(bars) { mutableStateOf(bars.lastIndex) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val (_, hi, step) = remember(bars) { niceRange(0.0, bars.maxOf { it.value }.coerceAtLeast(1.0)) }
    Column(modifier) {
        Text("${format(bars[picked].value)}  ·  ${bars[picked].detail}", style = MaterialTheme.typography.labelLarge)
        Canvas(
            Modifier.fillMaxWidth().height(height)
                .semantics { contentDescription = "$description: ${bars.joinToString { "${it.detail} ${format(it.value)}" }}" }
                .pointerInput(bars) {
                    detectTapGestures {
                        val left = 44.dp.toPx()
                        picked = ((it.x - left) / ((size.width - left) / bars.size)).toInt().coerceIn(bars.indices)
                    }
                }
        ) {
            val left = 44.dp.toPx()
            val top = 12.dp.toPx()
            val bottom = size.height - 22.dp.toPx()
            axis(measurer, style, grid, 0.0, hi, step, left, size.width, top, bottom, format)
            val slot = (size.width - left) / bars.size
            val w = (slot * 0.62f).coerceAtMost(32.dp.toPx())
            var labelEnd = -1f
            bars.forEachIndexed { i, b ->
                val h = (bottom - top) * (b.value / hi).toFloat()
                val x = left + slot * i + (slot - w) / 2
                val r = CornerRadius(4.dp.toPx())
                if (h > 0) {
                    val path = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                x, bottom - h, x + w, bottom, topLeftCornerRadius = r, topRightCornerRadius = r,
                            )
                        )
                    }
                    drawPath(path, if (i == picked) color else color.copy(alpha = 0.45f))
                }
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
