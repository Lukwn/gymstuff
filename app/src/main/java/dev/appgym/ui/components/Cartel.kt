package dev.appgym.ui.components

import android.content.res.AssetManager
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.appgym.domain.Fmt
import dev.appgym.ui.theme.gym
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/*
 * Las piezas del estilo «cartel»: una sola zona de acento por pantalla, titulares enormes en mayúsculas sobre el fondo de
 * la página y botones de tinta.
 */

/** La zona de acento de la pantalla, de borde a borde. Lo de dentro sale en su tinta. */
@Composable
fun AccentZone(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = Gutter, vertical = 16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val gym = MaterialTheme.gym
    CompositionLocalProvider(LocalContentColor provides gym.onObi) {
        Column(modifier.fillMaxWidth().background(gym.obi).padding(padding), content = content)
    }
}

/** Alto de cada línea de un titular respecto al cuerpo de letra. */
private const val LINE = 0.8f

/** Lo que se baja una línea para que sus tildes no pisen la de arriba. */
private const val ACCENT = 0.12f

private fun lineHeight(lines: List<String>, i: Int) = LINE + if (i > 0 && lines[i].any { it in "ÁÉÍÓÚÜÑ" }) ACCENT else 0f

/** Alto de un titular respecto al cuerpo de letra. */
private fun textHeight(lines: List<String>) = lines.indices.sumOf { lineHeight(lines, it).toDouble() }.toFloat() + 0.06f

/** Un titular ya repartido: [lines] a [size] píxeles de cuerpo. */
private class Fitted(val lines: List<String>, val size: Float) {
    val height: Float get() = size * textHeight(lines)
}

/** Prueba a partir [text] en una, dos o tres líneas y se queda con la letra más grande que cabe en [width] × [height]. */
private fun fit(text: String, measurer: TextMeasurer, style: TextStyle, width: Float, height: Float, cap: Float): Fitted {
    val probe = 100f
    val sample = style.copy(fontSize = probe.sp)
    // «5x5» o «B» no se quedan solas en una línea: van pegadas a la palabra de antes.
    val words = text.uppercase(Fmt.locale).trim().split(Regex("\\s+")).fold(emptyList<String>()) { done, word ->
        if (done.isNotEmpty() && (word.length == 1 || word.length == 2 && !word.last().isLetterOrDigit())) done.dropLast(1) + (done.last() + "\u00A0" + word)
        else done + word
    }
    val widths = HashMap<String, Float>()
    fun wide(line: String) = widths.getOrPut(line) {
        measurer.measure(line, sample, maxLines = 1, softWrap = false, density = Density(1f, 1f)).size.width / probe
    }
    var best = Fitted(listOf(words.joinToString(" ")), 0f)
    fun split(from: Int, lines: List<String>) {
        if (from == words.size) {
            val size = minOf(cap, width / lines.maxOf(::wide), height / textHeight(lines))
            if (size > best.size + 0.5f) best = Fitted(lines, size)
            return
        }
        if (lines.size == 3) return
        for (to in from + 1..words.size) split(to, lines + words.subList(from, to).joinToString(" "))
    }
    split(0, emptyList())
    return best
}

/** Titular en mayúsculas, a lo ancho: la letra más grande que entra en [maxHeight] sin pasar de [cap]. */
@Composable
fun BigTitle(
    text: String, modifier: Modifier = Modifier, maxHeight: Dp = 120.dp, cap: Dp = 150.dp, color: Color = LocalContentColor.current,
) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.displayLarge.copy(letterSpacing = (-0.005).em)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fitted = remember(text, constraints.maxWidth, maxHeight, cap, density) {
            with(density) { fit(text, measurer, style, constraints.maxWidth.toFloat(), maxHeight.toPx(), cap.toPx()) }
        }
        FittedTitle(text, fitted, style, color)
    }
}

@Composable
private fun FittedTitle(text: String, fitted: Fitted, style: TextStyle, color: Color) {
    val density = LocalDensity.current
    val (size, height) = with(density) { fitted.size.toSp() to fitted.height.toDp() }
    // Una línea por texto: así la altura es exacta y las tildes asoman por encima sin que Compose las aparte.
    Column(Modifier.height(height).padding(top = with(density) { (fitted.size * 0.06f).toDp() }).semantics(mergeDescendants = true) { heading(); contentDescription = text }) {
        fitted.lines.forEachIndexed { i, words ->
            val line = with(density) { (fitted.size * LINE).toDp() }
            val above = with(density) { (fitted.size * (lineHeight(fitted.lines, i) - LINE)).toDp() }
            Box(Modifier.padding(top = above).height(line).wrapContentSize(Alignment.CenterStart, unbounded = true)) {
                Text(words, color = color, style = style.copy(fontSize = size, lineHeight = LINE.em), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Cuánto ocupa un dibujo dentro de su cuadro (0..1) y por qué lados sale cortado. */
internal class ArtBounds(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val cutLeft: Boolean, val cutTop: Boolean, val cutRight: Boolean, val cutBottom: Boolean,
) {
    companion object {
        val full = ArtBounds(0f, 0f, 1f, 1f, cutLeft = true, cutTop = true, cutRight = true, cutBottom = true)
    }
}

private val bounds = ConcurrentHashMap<String, ArtBounds>()

/** Lo mide en la miniatura, que son 180 px: un par de milisegundos la primera vez. */
internal fun artBounds(assets: AssetManager, id: String): ArtBounds = bounds.getOrPut(id) {
    decode(assets, "illustrations/${id}_s.webp")?.let { image -> measure(image).also { image.recycle() } } ?: ArtBounds.full
}

private fun measure(image: Bitmap): ArtBounds {
    val w = image.width
    val h = image.height
    val pixels = IntArray(w * h).also { image.getPixels(it, 0, w, 0, 0, w, h) }
    fun solid(x: Int, y: Int) = pixels[y * w + x] ushr 24 > 100
    val columns = (0 until w).filter { x -> (0 until h).any { solid(x, it) } }
    val rows = (0 until h).filter { y -> (0 until w).any { solid(it, y) } }
    if (columns.isEmpty()) return ArtBounds.full
    // Rozar el borde no es estar cortado: hace falta que lo toque un trozo.
    fun cut(count: Int, at: (Int) -> Boolean) = (0 until count).count(at) > 3
    return ArtBounds(
        columns.first() / w.toFloat(), rows.first() / h.toFloat(), (columns.last() + 1) / w.toFloat(), (rows.last() + 1) / h.toFloat(),
        cutLeft = cut(h) { solid(0, it) }, cutTop = cut(w) { solid(it, 0) },
        cutRight = cut(h) { solid(w - 1, it) }, cutBottom = cut(w) { solid(it, h - 1) },
    )
}

/** Qué se dibuja en un [Poster]: una ilustración con sus discos o una foto. */
class PosterArt(val id: String? = null, val photo: String? = null, val weightKg: Double? = null, val barKg: Double? = null)

/**
 * El titular sobre la página y el dibujo en una franja de acento de [zone] de alto. Si el dibujo está entero por arriba,
 * el titular va encima y el aparato asoma de la franja hasta tocar las letras; si está cortado, llena la franja y el
 * titular va debajo. [top] es lo que ocupa la barra de estado, que queda sobre el fondo.
 */
@Composable
fun CartelPoster(
    title: String, art: PosterArt?, modifier: Modifier = Modifier, top: Dp = 0.dp, zone: Dp = 300.dp, titleHeight: Dp = 150.dp,
) {
    val assets = LocalContext.current.assets
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.displayLarge.copy(letterSpacing = (-0.005).em)
    val ink = MaterialTheme.colorScheme.onBackground
    val density = LocalDensity.current
    val box = art?.id?.let { remember(it) { artBounds(assets, it) } }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth
        fun title(max: Dp, cap: Dp) = with(density) { fit(title, measurer, style, (wide - Gutter * 2).toPx(), max.toPx(), cap.toPx()) }
        val inset = Modifier.padding(horizontal = Gutter)
        if (art == null || art.id == null && art.photo == null) {
            Box(Modifier.padding(top = top + 8.dp).then(inset)) { FittedTitle(title, title(titleHeight, 150.dp), style, ink) }
            return@BoxWithConstraints
        }
        // Apaisado o en tableta el dibujo no crece con el ancho: va centrado en la franja.
        val room = minOf(wide, 480.dp)
        val aside = (wide - room) / 2
        if (box == null || box.cutTop) {
            val fitted = title(minOf(titleHeight, 120.dp), 128.dp)
            Column {
                Spacer(Modifier.height(top))
                Box(Modifier.fillMaxWidth().height(zone).clipToBounds().background(MaterialTheme.gym.obi)) {
                    if (box == null) AsyncImage(File(art.photo!!), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else {
                        val side = maxOf(zone / (if (box.cutBottom) 1f else box.bottom), if (box.cutLeft || box.cutRight) room + 20.dp else 0.dp)
                        Drawing(art, side, aside + horizontal(box, room, side), 0.dp)
                    }
                }
                Box(inset.padding(top = 14.dp)) { FittedTitle(title, fitted, style, ink) }
            }
        } else {
            val fitted = title(titleHeight, 150.dp)
            val start = top + 8.dp
            val below = start + with(density) { fitted.height.toDp() }
            val overlap = with(density) { (fitted.size * 0.12f).toDp() }
            val side = when {
                box.cutLeft && box.cutRight -> maxOf(room, (zone + 30.dp) / (1 - box.top))
                box.cutLeft -> (room + 12.dp) / box.right
                box.cutRight -> (room + 12.dp) / (1 - box.left)
                else -> (room - 20.dp) / (box.right - box.left)
            }.coerceAtMost(460.dp * (room / 360.dp).coerceAtLeast(1f))
            val y = below - overlap - side * box.top
            val height = minOf(y + side * (if (box.cutBottom) 1f else box.bottom + 0.03f), below + zone + 18.dp)
            Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
                Box(inset.offset(y = start)) { FittedTitle(title, fitted, style, ink) }
                Box(Modifier.offset(y = below + 28.dp).fillMaxWidth().height((height - below - 28.dp).coerceAtLeast(0.dp)).background(MaterialTheme.gym.obi))
                Drawing(art, side, aside + horizontal(box, room, side), y)
            }
        }
    }
}

/** Los lados cortados se apoyan en el borde de la pantalla; si no, el dibujo va centrado. */
private fun horizontal(box: ArtBounds, room: Dp, side: Dp): Dp = when {
    box.cutLeft && box.cutRight -> (room - side) / 2
    box.cutLeft -> 0.dp
    box.cutRight -> room - side
    else -> (room - side * (box.left + box.right)) / 2
}

@Composable
private fun Drawing(art: PosterArt, side: Dp, x: Dp, y: Dp) {
    Box(Modifier.offset(x, y).wrapContentSize(Alignment.TopStart, unbounded = true)) {
        Illustration(art.id!!, onObi = true, Modifier.requiredSize(side), small = false, weightKg = art.weightKg, barKg = art.barKg)
    }
}

/** Avance en casillas: llenas las hechas. */
@Composable
fun Segments(done: Int, total: Int, modifier: Modifier = Modifier, color: Color = MaterialTheme.gym.obi, height: Dp = 10.dp) {
    if (total <= 0) return
    // Con muchas, los huecos se estrechan para que no desaparezcan las casillas.
    val gap = if (total <= 16) 4.dp else 2.dp
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        repeat(total) { i ->
            Box(Modifier.weight(1f).height(height).then(if (i < done) Modifier.background(color) else Modifier.border(if (total <= 16) 2.dp else 1.dp, color)))
        }
    }
}

/** Texto de una línea que encoge hasta caber. */
@Composable
internal fun OneLine(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, min: Int = 14) {
    Text(
        text, modifier, color = color, style = style, maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = min.sp, maxFontSize = style.fontSize),
    )
}

/** Una cifra a lo grande con su [unit] pequeña al lado: encoge hasta caber en una línea. */
@Composable
fun BigNumber(value: String, modifier: Modifier = Modifier, unit: String = "", size: Dp = 118.dp, color: Color = LocalContentColor.current) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.displayLarge.copy(letterSpacing = (-0.015).em, fontFeatureSettings = "tnum")
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$value $unit".trim() }) {
        val small = 0.26f
        val fitted = remember(value, unit, constraints.maxWidth, size, density) {
            fun wide(text: String) = measurer.measure(text, style.copy(fontSize = 100.sp), maxLines = 1, softWrap = false, density = Density(1f, 1f)).size.width / 100f
            val total = wide(value) + if (unit.isEmpty()) 0f else wide(unit) * small + 0.05f
            minOf(with(density) { size.toPx() }, constraints.maxWidth / total.coerceAtLeast(0.1f) * 0.985f)
        }
        val (letter, box) = with(density) { fitted.toSp() to (fitted * LINE).toDp() }
        // La coma cuelga por debajo de la línea: se deja asomar en vez de reservarle sitio.
        Row(Modifier.height(box).wrapContentSize(Alignment.CenterStart, unbounded = true)) {
            Text(value, Modifier.alignByBaseline(), color = color, style = style.copy(fontSize = letter, lineHeight = LINE.em), maxLines = 1, softWrap = false)
            if (unit.isNotEmpty()) Text(
                unit, Modifier.alignByBaseline().padding(start = with(density) { (fitted * 0.05f).toDp() }), color = color,
                style = style.copy(fontSize = with(density) { (fitted * small).coerceAtLeast(18.sp.toPx()).toSp() }, letterSpacing = 0.em), maxLines = 1, softWrap = false,
            )
        }
    }
}
