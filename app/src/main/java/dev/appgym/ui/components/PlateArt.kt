package dev.appgym.ui.components

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as NativeCanvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.app
import dev.appgym.domain.PlateAxis
import dev.appgym.domain.PlateLoad
import dev.appgym.domain.PlateScene
import dev.appgym.domain.plateLoad
import dev.appgym.domain.pointAt
import dev.appgym.domain.spriteKey
import dev.appgym.domain.stack
import dev.appgym.ui.theme.gym
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Los discos de [weightKg] según la unidad y los discos de Ajustes; null si no hay escena o peso. */
@Composable
fun rememberPlateLoad(scene: PlateScene?, weightKg: Double?, barKg: Double?): PlateLoad? {
    if (scene == null || weightKg == null) return null
    val settings by LocalContext.current.app.settings.state.collectAsStateWithLifecycle()
    val unit = settings.weightUnit
    val available = settings.plates()
    return remember(scene, weightKg, barKg, unit, available) { plateLoad(weightKg, barKg, scene, unit, available) }
}

private val sheets = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}

internal fun decode(assets: AssetManager, path: String): Bitmap? =
    runCatching { assets.open(path).use(BitmapFactory::decodeStream) }.getOrNull()

/** Los discos nuevos a partir de [from] van entrando según avanza [progress]. */
private class Entrance(val from: Int, start: Float) {
    val progress = Animatable(start)
}

private val decelerate = Easing { 1 - (1 - it).pow(3) }

/** La ilustración [id] montada por capas con los discos de [load]. */
@Composable
internal fun PlateArt(
    id: String, scene: PlateScene, load: PlateLoad, onObi: Boolean, modifier: Modifier, small: Boolean, description: String?,
) {
    val app = LocalContext.current.app
    val path = "plates/$id${if (small) "_s" else ""}.webp"
    var sheet by remember(path) { mutableStateOf(sheets.get(path)) }
    LaunchedEffect(path) {
        if (sheet == null) sheet = withContext(Dispatchers.IO) { decode(app.assets, path)?.also { sheets.put(path, it) } }
    }

    val settings by app.settings.state.collectAsStateWithLifecycle()
    val thickness = illustrations().plates.thickness
    val unit = settings.weightUnit
    val keys = remember(load, unit, thickness) { load.perSide.mapNotNull { spriteKey(it, unit, thickness) } }

    val previous = remember(id) { arrayOfNulls<List<String>>(1) }
    val entrance = remember(id, keys) {
        val before = previous[0]
        previous[0] = keys
        val same = before?.zip(keys)?.takeWhile { (a, b) -> a == b }?.size ?: keys.size
        Entrance(same, if (small || same >= keys.size) 1f else 0f)
    }
    // Animatable respeta por sí solo la escala de animación del sistema.
    LaunchedEffect(entrance) { entrance.progress.animateTo(1f, tween(260, easing = decelerate)) }

    val accent = MaterialTheme.gym.obi
    val paint = remember(accent, onObi) {
        Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(illustrationMatrix(accent.takeUnless { onObi })) }
    }
    val semantics = if (description == null) modifier else modifier.semantics { contentDescription = description }
    Canvas(semantics) {
        val bitmap = sheet ?: return@Canvas
        val side = min(size.width, size.height)
        val progress = entrance.progress.value
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            val saved = canvas.save()
            canvas.translate((size.width - side) / 2, (size.height - side) / 2)
            Painter(canvas, bitmap, paint, side, if (small) 8 else 0).scene(scene, keys, thickness, entrance.from, progress)
            canvas.restoreToCount(saved)
        }
    }
}

/** Misma composición que la función `compone` con la que se revisan las hojas. */
internal class Painter(
    val canvas: NativeCanvas, val sheet: Bitmap, val paint: Paint, val side: Float, val offset: Int,
) {
    private val source = Rect()
    private val target = RectF()

    fun scene(scene: PlateScene, keys: List<String>, thickness: Map<String, Double>, from: Int, progress: Float) {
        piece(scene.base)
        for (axis in scene.axes) axis(axis, keys, thickness, from, progress)
    }

    private fun axis(axis: PlateAxis, keys: List<String>, thickness: Map<String, Double>, from: Int, progress: Float) {
        val stack = axis.stack(keys, thickness)
        if (stack.discs.isEmpty()) return
        val end = stack.end
        val collarFits = end + 0.03 < axis.length + 0.02
        fun disc(i: Int) {
            val (key, at) = stack.discs[i]
            val t = if (i >= from) progress else 1f
            paint.alpha = (min(1f, t * 1.6f) * 255).toInt()
            move(axis, axis.parts[key], at + (1 - t) * (axis.length - at) * 0.9)
            paint.alpha = 255
        }
        if (axis.near) {
            stack.discs.indices.forEach(::disc)
            if (collarFits) move(axis, axis.parts["collar"], end)
            val face = end + if (collarFits) 0.03 else 0.0
            if (face < axis.length) sleeve(axis, face)
        } else {
            if (collarFits) move(axis, axis.parts["collar"], end)
            stack.discs.indices.reversed().forEach(::disc)
        }
        piece(axis.parts["front"])
    }

    /** La pieza llevada del sitio en que está dibujada a [distance] a lo largo del eje. */
    private fun move(axis: PlateAxis, part: List<Double>?, distance: Double) {
        val to = axis.pointAt(distance)
        val (x, y, scale) = axis.ref
        val s = to[2] / scale
        piece(part) { px, py -> (to[0] + (px - x) * s).toFloat() to (to[1] + (py - y) * s).toFloat() }
    }

    /** El manguito que asoma por delante del cierre: un semiplano más la elipse de su borde. */
    private fun sleeve(axis: PlateAxis, face: Double) {
        val p = axis.pointAt(face)
        val q = axis.pointAt(face + 0.05)
        val length = hypot(q[0] - p[0], q[1] - p[1]).takeIf { it > 0 } ?: 1.0
        val dx = (q[0] - p[0]) / length
        val dy = (q[1] - p[1]) / length
        val w = 0.2
        fun Path.point(x: Double, y: Double, first: Boolean) {
            val px = ((p[0] + x) * side).toFloat()
            val py = ((p[1] + y) * side).toFloat()
            if (first) moveTo(px, py) else lineTo(px, py)
        }
        val beyond = Path().apply {
            point(-dy * w, dx * w, true)
            point(dx - dy * w, dy + dx * w, false)
            point(dx + dy * w, dy - dx * w, false)
            point(dy * w, -dx * w, false)
            close()
        }
        val s = p[2] / axis.ref[2] * 1.12
        val rim = Path().apply {
            val (ax, ay, bx, by) = axis.rim
            for (i in 0 until 24) {
                val t = i * 2 * Math.PI / 24
                point((ax * cos(t) + bx * sin(t)) * s, (ay * cos(t) + by * sin(t)) * s, i == 0)
            }
            close()
        }
        beyond.op(rim, Path.Op.UNION)
        val saved = canvas.save()
        canvas.clipPath(beyond)
        piece(axis.parts["sleeve"])
        canvas.restoreToCount(saved)
    }

    private fun piece(part: List<Double>?, place: (Float, Float) -> Pair<Float, Float> = { x, y -> x to y }) {
        if (part == null || part.size < offset + 8) return
        val (x0, y0) = place(part[offset].toFloat(), part[offset + 1].toFloat())
        val (x1, y1) = place(part[offset + 2].toFloat(), part[offset + 3].toFloat())
        val x = part[offset + 4].toInt()
        val y = part[offset + 5].toInt()
        source.set(x, y, x + part[offset + 6].toInt(), y + part[offset + 7].toInt())
        target.set(x0 * side, y0 * side, x1 * side, y1 * side)
        canvas.drawBitmap(sheet, source, target, paint)
    }
}
