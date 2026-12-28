package dev.appgym.ui.week

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlin.math.roundToInt

/** El lienzo de la maqueta: 344 × 730 dp, sin contar las barras del sistema. */
private val DesignWidth = 344.dp
private val DesignHeight = 730.dp
private const val MAX_FONT_SCALE = 1.3f
private const val MAX_ZOOM = 1.6f

/**
 * Medidas del lienzo en dp de diseño. [width] × [height] es la zona útil (nunca menor que la maqueta); [top] y [bottom]
 * son las barras del sistema, hasta donde llegan los fondos. [touch] son 48 dp reales.
 */
internal class Frame(val width: Dp, val height: Dp, val top: Dp, val bottom: Dp, val touch: Dp) {
    /** Lo que sobra de alto respecto a la maqueta. */
    val extra: Dp get() = height - DesignHeight
    val full: Dp get() = top + height + bottom
}

/**
 * Pantalla a sangre que encaja la maqueta en cualquier móvil: escala la densidad para que quepa entera y deja al
 * contenido estirarse en la dimensión que sobre.
 */
@Composable
internal fun Poster(content: @Composable BoxScope.(Frame) -> Unit) {
    val density = LocalDensity.current
    val top = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val width = maxWidth
        val height = maxHeight
        BoxWithConstraints(Modifier.fillMaxSize().navigationBarsPadding()) {
            val bottom = height - maxHeight
            val safe = maxHeight - top
            val zoom = minOf(width / DesignWidth, safe / DesignHeight, MAX_ZOOM)
            val frame = Frame(width / zoom, safe / zoom, top / zoom, bottom / zoom, 48.dp / min(zoom.dp, 1.dp).value)
            val scaled = Density(density.density * zoom, density.fontScale.coerceAtMost(MAX_FONT_SCALE))
            CompositionLocalProvider(LocalDensity provides scaled) {
                Box(Modifier.fillMaxWidth().height(frame.full)) { content(frame) }
            }
        }
    }
}

/** Iconos de la barra de estado según lo que haya debajo: [text] es el color del texto de la cabecera. */
@Composable
internal fun StatusIcons(text: Color) {
    val view = LocalView.current
    // Un diálogo tiene su propia ventana, y manda la suya.
    val window = (view.parent as? DialogWindowProvider)?.window ?: LocalActivity.current?.window ?: return
    val dark = text.luminance() < 0.5f
    DisposableEffect(dark) {
        val bars = WindowCompat.getInsetsController(window, view)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = dark
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

/** Una franja recta de lado a lado, a [top] del borde físico de arriba. */
@Composable
internal fun Slab(
    top: Dp,
    height: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val onColor = if (color == colors.background) colors.onBackground else colors.onSurface
    Box(Modifier.offset(y = top).fillMaxWidth().height(height).clipToBounds().background(color).then(modifier)) {
        CompositionLocalProvider(LocalContentColor provides onColor) { content() }
    }
}

/** Titulares y cifras: condensada, con el tamaño fijado por la maqueta y no por la letra del sistema. */
@Composable
internal fun condensed(size: Int, line: Int): TextStyle {
    val fixed = with(LocalDensity.current) { size.dp.toSp() }
    return MaterialTheme.typography.displayLarge.copy(
        fontSize = fixed,
        lineHeight = (line.toFloat() / size).em,
        letterSpacing = if (size > 100) (-0.02).em else (-0.01).em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

@Composable internal fun d1() = condensed(112, 92)
@Composable internal fun d2() = condensed(72, 64)
@Composable internal fun d3() = condensed(44, 42)
@Composable internal fun d4() = condensed(28, 29)
@Composable internal fun d5() = condensed(23, 24)

/** Alto de línea de Barlow sin apretar, en em. */
private const val NATURAL_LINE = 1.2f

/**
 * Compose no aprieta la primera ni la última línea por debajo del alto natural de la fuente; esto recorta la caja a lo
 * que pide la maqueta, repartido arriba y abajo.
 */
private fun Density.excess(style: TextStyle): Int =
    if (!style.lineHeight.isEm) 0
    else (style.fontSize.toPx() * (NATURAL_LINE - style.lineHeight.value)).coerceAtLeast(0f).roundToInt()

private fun Modifier.lineBox(style: TextStyle) = layout { measurable, constraints ->
    val extra = excess(style)
    val roomy = if (constraints.hasBoundedHeight) constraints.copy(maxHeight = constraints.maxHeight + extra) else constraints
    val placeable = measurable.measure(roomy)
    layout(placeable.width, (placeable.height - extra).coerceAtLeast(0)) { placeable.place(0, -extra / 2) }
}

/** Titular o cifra en una sola pieza, sin encoger. */
@Composable
internal fun Display(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, align: TextAlign? = null) {
    Text(
        text, modifier.lineBox(style), color = color.takeOrElse { LocalContentColor.current },
        style = style, textAlign = align, maxLines = 1, softWrap = false,
    )
}

/** Texto corrido: este sí sigue a la letra del sistema. */
@Composable
internal fun body(size: Int = 15, line: Int = 21, bold: Boolean = false): TextStyle =
    MaterialTheme.typography.bodyMedium.copy(
        fontSize = size.sp,
        lineHeight = (line.toFloat() / size).em,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
    )

@Composable internal fun small() = body(13, 18)
@Composable internal fun lead() = body(18, 25)

/**
 * Texto que se encoge hasta caber en su caja: en [maxLines] líneas, sin pasarse de alto y sin partir palabras.
 * Las líneas van en em para que la altura encoja a la vez.
 */
@Composable
internal fun FitText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Start,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val box = constraints
        val fitted = remember(text, style, box, maxLines, density) {
            var fitted = style
            while (fitted.fontSize.value > 8f) {
                val result = measurer.measure(text, fitted, constraints = Constraints(maxWidth = box.maxWidth))
                val wordsKept = (0 until result.lineCount - 1).all { text[result.getLineEnd(it) - 1].isWhitespace() }
                if (wordsKept && result.lineCount <= maxLines && result.size.height - density.excess(fitted) <= box.maxHeight) break
                fitted = fitted.copy(fontSize = fitted.fontSize * 0.95f)
            }
            fitted
        }
        Text(
            text,
            (if (align == TextAlign.Start) Modifier else Modifier.fillMaxWidth()).lineBox(fitted),
            color = color.takeOrElse { LocalContentColor.current },
            style = fitted,
            textAlign = align,
        )
    }
}
