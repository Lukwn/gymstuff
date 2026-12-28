package dev.appgym.ui.workout

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.appgym.domain.Fmt
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.illustrationMatrix
import dev.appgym.ui.theme.gym
import dev.appgym.ui.week.StatusIcons
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Cuándo toca el suelo la barra y cuánto dura todo, en ms. */
private const val HIT = 330f
private const val TOTAL = 1500

private fun part(time: Float, from: Float, length: Float) = ((time - from) / length).coerceIn(0f, 1f)

/** La única pantalla a todo color: cae la barra, da un rebote y el magnesio sale de donde apoya cada disco. */
@Composable
internal fun RecordScreen(record: BeatenRecord, onDismiss: () -> Unit) = Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
) {
    val gym = MaterialTheme.gym
    val clock = remember { Animatable(0f) }
    // Con las animaciones quitadas, Animatable salta solo al final.
    LaunchedEffect(Unit) { clock.animateTo(TOTAL.toFloat(), tween(TOTAL, delayMillis = 150, easing = LinearEasing)) }
    StatusIcons(gym.onObi)
    CompositionLocalProvider(LocalContentColor provides gym.onObi) {
        BoxWithConstraints(Modifier.fillMaxSize().background(gym.obi)) {
            val titleHeight = if (maxHeight < 500.dp) 84.dp else 140.dp
            Scene { clock.value }
            // Apaisado, el texto se queda en la mitad libre de la escena.
            val text = if (maxWidth > maxHeight) Modifier.fillMaxWidth(0.5f) else Modifier.fillMaxWidth()
            Column(text.safeDrawingPadding().padding(horizontal = Gutter, vertical = 12.dp)) {
                BigTitle(
                    "Récord",
                    Modifier.graphicsLayer {
                        val time = clock.value
                        val at = part(time, HIT, 170f)
                        val scale = if (at >= 1f) 1f else 1.45f - 0.45f * (1f - 2f.pow(-10f * at))
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        alpha = if (time < HIT) 0f else 1f
                        scaleX = scale
                        scaleY = scale
                    },
                    maxHeight = titleHeight,
                )
                Column(
                    Modifier.padding(top = 14.dp).graphicsLayer { alpha = part(clock.value, HIT + 120f, 120f) }
                        .clearAndSetSemantics { contentDescription = "${Fmt.num(record.to)} ${record.unit}. ${record.detail}" },
                ) {
                    Figure(record) { clock.value }
                    Text(record.detail, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
                }
                Box(Modifier.weight(1f))
                Button(
                    onDismiss, Modifier.fillMaxWidth().heightIn(min = 60.dp), shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = gym.onObi, contentColor = gym.obi),
                ) { Text("SEGUIR", style = MaterialTheme.typography.headlineLarge) }
            }
        }
    }
}

/** La cifra sube de la marca anterior a la nueva; al parar sale exacta, con todos sus decimales. */
@Composable
private fun Figure(record: BeatenRecord, time: () -> Float) {
    val last = Fmt.num(record.to)
    val whole = record.from % 1.0 == 0.0 && record.to % 1.0 == 0.0
    val shown by remember(record) {
        derivedStateOf {
            val q = part(time(), 620f, 800f)
            val eased = if (q < 0.5f) 4 * q * q * q else 1 - (-2 * q + 2).pow(3) / 2
            if (q >= 1f) last else Fmt.num(record.from + (record.to - record.from) * eased, if (whole) 0 else 1)
        }
    }
    val size = with(LocalDensity.current) { (if (last.length <= 5) 92.dp else if (last.length == 6) 78.dp else 60.dp).toSp() }
    val style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(shown, Modifier.alignByBaseline(), style = style.copy(fontSize = size, lineHeight = size), maxLines = 1, softWrap = false)
        Text(record.unit, Modifier.alignByBaseline(), style = style.copy(fontSize = size * 0.4f, lineHeight = size), maxLines = 1, softWrap = false)
    }
}

/*
 * La escena está dibujada sobre una pantalla de 360 × 700: SCALE y (LEFT, TOP) llevan las coordenadas del dibujo a ella.
 * Los grises son los de las ilustraciones y no cambian con el tema.
 */
private const val SCALE = 0.6f
private const val LEFT = -8f
private const val TOP = 250f
private val Outline = Color(0xFF0B0B0B)

private class Face(val color: Color, vararg points: Int) {
    val path = outline(points, close = true)
}

private class Edge(val color: Color, val width: Float, vararg points: Int) {
    val path = outline(points, close = false)
}

private fun outline(points: IntArray, close: Boolean) = Path().apply {
    for (i in points.indices step 2) {
        val x = points[i] / 2f
        val y = (points[i + 1] + 330) / 2f
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    if (close) close()
}

/** La tarima: las tres planchas y sus cantos. */
private val faces = listOf(
    Face(Color(0xFF3A3A3A), -40, 300, 1000, 440, 1171, 1179, 428, 890, 380, 860, -40, 690),
    Face(Color(0xFF5D5D5D), -40, 195, 470, 301, -40, 467),
    Face(Color(0xFFC8C8C8), -40, 467, 470, 301, 1071, 428, 425, 857, 412, 857, -40, 673),
    Face(Color(0xFF5D5D5D), 1071, 428, 1500, 517, 1500, 660, 1171, 1179, 428, 860),
    Face(Color(0xFF8F8F8F), -40, 673, 412, 857, 412, 910, -40, 718),
    Face(Color(0xFF404040), 428, 860, 1171, 1179, 1171, 1243, 428, 920),
    Face(Color(0xFF2A2A2A), 1171, 1179, 1500, 660, 1500, 712, 1171, 1243),
)
private val edges = listOf(
    Edge(Color(0xFFEEEEEE), 1.6f, -40, 673, 412, 857),
    Edge(Color(0xFF777777), 1.6f, 428, 860, 1171, 1179),
    Edge(Outline, 2.4f, -40, 467, 470, 301),
    Edge(Outline, 2.4f, 1071, 428, 420, 858, 420, 912),
    Edge(Outline, 3.4f, -40, 195, 1500, 517),
    Edge(Outline, 3.4f, -40, 718, 412, 910, 428, 920, 1171, 1243, 1500, 712),
)
private val barShadow = outline(intArrayOf(50, 330, 1500, 648, 1500, 708, 50, 352), close = true)

private class Puff(
    val x: Float, val y: Float, val dx: Float, val dy: Float, val front: Boolean,
    val radius: Float, val rise: Float, val delay: Float, val life: Float,
)

private class Chip(val x: Float, val y: Float, val vx: Float, val vy: Float, val radius: Float, val spin: Float, val life: Float)

/** Azar con semilla: el golpe es siempre el mismo, que es el que se ajustó a ojo. */
private class Dice(private var state: Int) {
    fun roll(from: Float, to: Float): Float {
        state += 0x6D2B79F5
        var t = (state xor (state ushr 15)) * (1 or state)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return from + (to - from) * ((t xor (t ushr 14)).toUInt().toDouble() / 4294967296.0).toFloat()
    }
}

private val dust: Pair<List<Puff>, List<Chip>> = run {
    val dice = Dice(11)
    // Se abre a ras de suelo por los ejes de la tarima: a lo largo de la barra y hacia quien mira. Repite, menor, al rebotar.
    fun burst(x: Float, y: Float, size: Float, count: Int, delay: Float) = List(count) { i ->
        val angle = (i + dice.roll(0f, 0.4f)) / count * 2 * PI.toFloat()
        val reach = dice.roll(58f, 96f) * size * if (delay > 0) 0.62f else 1f
        Puff(
            x, y, (cos(angle) - sin(angle) * 0.5f) * reach, (cos(angle) * 0.21f + sin(angle) * 0.32f) * reach, sin(angle) > -0.1f,
            radius = dice.roll(20f, 36f) * size, rise = dice.roll(4f, 22f) * size, delay = delay + dice.roll(0f, 30f),
            life = if (delay > 0) dice.roll(430f, 480f) else dice.roll(640f, 700f),
        )
    }
    val puffs = burst(492f, 490f, 1f, 15, 0f) + burst(12f, 352f, 0.72f, 11, 0f) +
        burst(492f, 490f, 0.55f, 8, 185f) + burst(12f, 352f, 0.4f, 6, 185f)
    // Trocitos de magnesio, rasantes a los lados: nunca por delante del disco.
    val chips = List(18) { i ->
        val near = i < 12
        val side = if (i % 2 == 1) 1 else -1
        val size = if (near) 1f else 0.7f
        val speed = dice.roll(230f, 520f) * size
        Chip(
            (if (near) 492f else 12f) + side * dice.roll(34f, 60f) * size, if (near) 482f else 346f,
            vx = side * speed, vy = -dice.roll(120f, 330f),
            radius = dice.roll(3f, 6.5f) * size, spin = dice.roll(-14f, 14f), life = dice.roll(430f, 640f),
        )
    }
    puffs to chips
}

@Composable
private fun Scene(time: () -> Float) {
    val assets = LocalContext.current.assets
    val bar = remember { runCatching { assets.open("record_bar.webp").use(BitmapFactory::decodeStream).asImageBitmap() }.getOrNull() }
    val gray = remember { ColorFilter.colorMatrix(ColorMatrix(illustrationMatrix(null))) }
    Canvas(Modifier.fillMaxSize()) {
        val ms = time()
        // Apoyada abajo. Apaisado, a la derecha y recortada por arriba.
        val scale = if (size.width > size.height) size.width / 2 / 360f else size.width / 360f
        val x = size.width - 360 * scale
        val y = if (size.width > size.height) size.height * 0.5f - 455 * scale else size.height - 700 * scale
        val shake = if (ms > HIT) 5 * exp(-(ms - HIT) / 80) * cos((ms - HIT) / 22) else 0f
        withTransform({
            clipRect(left = x)
            translate(x + LEFT * scale, y + (TOP + shake) * scale)
            scale(scale * SCALE, scale * SCALE, Offset.Zero)
        }) { scene(ms, bar, gray) }
    }
}

private fun DrawScope.scene(ms: Float, bar: ImageBitmap?, gray: ColorFilter) {
    faces.forEach { drawPath(it.path, it.color) }
    val fall = (ms / HIT).coerceAtMost(1f)
    val shade = Color.Black.copy(alpha = 0.52f * (0.25f + 0.75f * fall * fall))
    drawPath(barShadow, shade)
    rotate(12f, Offset(528f, 476f)) { drawOval(shade, Offset(478f, 457f), Size(100f, 38f)) }
    rotate(12f, Offset(40f, 336f)) { drawOval(shade, Offset(6f, 325f), Size(68f, 22f)) }
    edges.forEach { drawPath(it.path, it.color, style = Stroke(it.width, join = StrokeJoin.Round)) }

    dust(ms - HIT, front = false)
    val bounce = sin(PI.toFloat() * part(ms, HIT, 175f))
    val drop = if (ms < HIT) -430 * (1 - fall * fall) else -13 * bounce
    val tilt = if (ms < HIT) -3.2f * (1 - fall * fall) else -0.9f * bounce
    if (bar != null) translate(0f, 160f + drop / SCALE) {
        rotate(tilt, Offset(720 * 0.68f, 360 * 0.9f)) { drawImage(bar, colorFilter = gray) }
    }
    dust(ms - HIT, front = true)
}

/** Nubes planas con contorno negro y sombra gris, como el resto del dibujo. */
private fun DrawScope.dust(ms: Float, front: Boolean) {
    if (ms <= 0 || ms > 1200) return
    fun out(x: Float) = 1 - (1 - x).pow(3)
    val live = dust.first.mapNotNull { p ->
        val t = ms - p.delay
        if (p.front != front || t <= 0 || t >= p.life) return@mapNotNull null
        val q = t / p.life
        val shrink = 1 - part(q, 0.42f, 0.58f).pow(2.6f)
        if (q > 0.4f && shrink < 0.62f) return@mapNotNull null
        val spread = out(part(t, 0f, 380f))
        Triple(
            p.x + p.dx * spread * (1 - 0.12f * part(q, 0.5f, 0.5f)), p.y + p.dy * spread - p.rise * out(q),
            p.radius * out(part(t, 0f, 120f)) * shrink,
        )
    }.filter { it.third >= 5 }
    fun blob(color: Color, x: Float, y: Float, r: Float) =
        rotate(11.5f, Offset(x, y)) { drawOval(color, Offset(x - r * 1.12f, y - r * 0.92f), Size(r * 2.24f, r * 1.84f)) }
    live.forEach { (x, y, r) -> blob(Outline, x, y, r + 2.6f) }
    live.forEach { (x, y, r) -> blob(Color(0xFFB4B4B4), x, y, r) }
    live.forEach { (x, y, r) -> blob(Color.White, x - r * 0.13f, y - r * 0.18f, r * 0.84f) }
    if (!front) return
    for (c in dust.second) {
        val q = ms / c.life
        if (q >= 1) continue
        val s = ms / 1000
        val k = c.radius * (1 - q.pow(3))
        val at = Offset(c.x + c.vx * s, c.y + c.vy * s + 1100 * s * s)
        val piece = Path().apply {
            moveTo(at.x - k, at.y - k * 0.5f)
            lineTo(at.x + k * 0.4f, at.y - k)
            lineTo(at.x + k, at.y + k * 0.3f)
            lineTo(at.x - k * 0.3f, at.y + k * 0.9f)
            close()
        }
        rotate(Math.toDegrees((c.spin * s).toDouble()).toFloat(), at) {
            drawPath(piece, Outline, style = Stroke(3.2f, join = StrokeJoin.Round))
            drawPath(piece, Color.White)
        }
    }
}
