package dev.appgym.ui.theme

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val HERO_SLOPE = 0.105f

/** Corte inferior en diagonal hacia arriba a la derecha (portada de Inicio). */
fun SlantBottomShape(slope: Float = HERO_SLOPE) = GenericShape { size, _ ->
    val c = (size.width * slope).coerceAtMost(size.height * 0.35f)
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height - c)
    lineTo(0f, size.height)
    close()
}

/** Corte superior en diagonal complementario al de la portada. */
fun SlantTopShape(slope: Float = HERO_SLOPE) = GenericShape { size, _ ->
    val c = (size.width * slope).coerceAtMost(size.height * 0.35f)
    moveTo(0f, c)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** Mitad izquierda de una barra partida en diagonal (`Empezar`, buscador, barra de descanso). */
fun SlantRightShape(ratio: Float = 0.25f) = GenericShape { size, _ ->
    val c = (size.height * ratio).coerceAtMost(size.width * 0.45f)
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo((size.width - c).coerceAtLeast(0f), size.height)
    lineTo(0f, size.height)
    close()
}

/** Mitad derecha de una barra partida en diagonal (`Otro entreno`, filtros). */
fun SlantLeftShape(ratio: Float = 0.25f) = GenericShape { size, _ ->
    val c = (size.height * ratio).coerceAtMost(size.width * 0.45f)
    moveTo(c, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** Celda en paralelogramo (fichas, días marcados, botón `+`). */
fun SlantParallelogramShape(skewFraction: Float = 0.18f) = GenericShape { size, _ ->
    val dx = (size.height * skewFraction).coerceAtMost(size.width * 0.35f)
    moveTo(dx, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - dx, size.height)
    lineTo(0f, size.height)
    close()
}

/** Carcasa lateral derecha tallada en diagonal (muesca de página). */
fun RailShellShape(flatBottom: Boolean = false) = GenericShape { size, _ ->
    val bevel = (size.width * 0.24f).coerceAtMost(size.height * 0.15f)
    moveTo(size.width, 0f)
    lineTo(0f, bevel)
    lineTo(0f, if (flatBottom) size.height else size.height - bevel)
    lineTo(size.width, size.height)
    close()
}

/** Pestaña activa dentro de la barra lateral. */
fun RailTabShape(first: Boolean = false, last: Boolean = false) = GenericShape { size, _ ->
    val cut = size.height * 0.12f
    moveTo(0f, if (first) 0f else cut)
    lineTo(size.width, 0f)
    lineTo(size.width, if (last) size.height else size.height - cut)
    lineTo(0f, size.height)
    close()
}

/** Solapa la viñeta superior según la pendiente de la portada dejando exactamente [seam] de surco. */
fun Modifier.overlapSlantTop(seam: Dp = 5.dp, slope: Float = HERO_SLOPE): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val overlap = ((placeable.width * slope) - seam.toPx()).toInt().coerceAtLeast(0)
    layout(placeable.width, (placeable.height - overlap).coerceAtLeast(0)) {
        placeable.placeRelative(0, -overlap)
    }
}

/** Acerca una pieza diagonal a su vecina izquierda sin dejar hueco en el borde derecho. */
fun Modifier.overlapSlantStart(amount: Dp): Modifier = layout { measurable, constraints ->
    val dx = amount.roundToPx()
    val extra = if (constraints.hasBoundedWidth) {
        constraints.copy(minWidth = (constraints.minWidth + dx).coerceAtMost(constraints.maxWidth + dx), maxWidth = constraints.maxWidth + dx)
    } else constraints
    val placeable = measurable.measure(extra)
    layout((placeable.width - dx).coerceAtLeast(0), placeable.height) {
        placeable.placeRelative(-dx, 0)
    }
}
