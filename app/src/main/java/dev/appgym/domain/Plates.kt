package dev.appgym.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Capas para dibujar los discos sobre las ilustraciones (assets/plates.json). */
@Serializable
data class PlateIndex(
    /** Grosor de cada disco dibujado, por sus kg. */
    val thickness: Map<String, Double> = emptyMap(),
    /** Id de ilustración → sus capas. */
    val scenes: Map<String, PlateScene> = emptyMap(),
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(raw: String): PlateIndex = json.decodeFromString(raw)
    }
}

/**
 * Cada pieza son 16 números: 8 de la hoja grande y 8 de la pequeña; cada 8, destino x0, y0, x1, y1 (0..1) y
 * recorte x, y, ancho, alto en píxeles de la hoja.
 */
@Serializable
data class PlateScene(
    /** kg sin discos si el usuario no dice otra cosa. */
    val empty: Double,
    /** Lo que se carga es una barra. */
    val bar: Boolean,
    val base: List<Double>,
    /** En orden de pintado. */
    val axes: List<PlateAxis>,
) {
    val sides: Int get() = axes.size
}

@Serializable
data class PlateAxis(
    val near: Boolean,
    val length: Double,
    val step: Double,
    /** 12 puntos [x, y, escala], uno cada [step] a lo largo del eje. */
    val points: List<List<Double>>,
    /** Sitio [x, y, escala] en el que están dibujadas las piezas sueltas. */
    val ref: List<Double>,
    val rim: List<Double>,
    val parts: Map<String, List<Double>>,
)

/** Discos colocados (clave y centro) y por dónde acaba el último. */
data class PlateStack(val discs: List<Pair<String, Double>>, val end: Double)

/** De dentro afuera; los que ya no caben en el eje se quedan fuera. */
fun PlateAxis.stack(keys: List<String>, thickness: Map<String, Double>): PlateStack {
    var end = 0.0
    val placed = mutableListOf<Pair<String, Double>>()
    for (key in keys) {
        val width = thickness[key] ?: continue
        if (end + width > length + 0.02) break
        placed += key to end + width / 2
        end += width + 0.003
    }
    return PlateStack(placed, end)
}

/** [x, y, escala] del eje a [distance] de su arranque. */
fun PlateAxis.pointAt(distance: Double): DoubleArray {
    val t = (distance / step).coerceIn(0.0, points.size - 1.001)
    val i = t.toInt()
    return DoubleArray(3) { points[i][it] + (points[i + 1][it] - points[i][it]) * (t - i) }
}

/** Medidas de disco que existen en cada unidad. */
fun plateSizes(unit: WeightUnit): List<Double> =
    if (unit == WeightUnit.KG) listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25, 0.5)
    else listOf(55.0, 45.0, 35.0, 25.0, 10.0, 5.0, 2.5)

/** El dibujo que más se parece en peso a un disco de [size] en la unidad del usuario. */
fun spriteKey(size: Double, unit: WeightUnit, thickness: Map<String, Double>): String? {
    val kg = Fmt.toKg(size, unit)
    return thickness.keys.minByOrNull { abs(it.toDouble() - kg) }
}

private fun cents(v: Double): Double = (v * 100).roundToInt() / 100.0

/** Lo que pesa sin discos, en la unidad del usuario: lo dicho en el ejercicio ([barKg]) o lo de la ilustración. */
fun emptyWeight(barKg: Double?, scene: PlateScene, unit: WeightUnit): Double = when {
    barKg != null -> cents(barKg * unit.perKg)
    unit == WeightUnit.KG -> scene.empty
    // En libras las barras no son la conversión de las de kilos.
    scene.empty == 20.0 -> 45.0
    scene.empty == 10.0 -> 25.0
    else -> cents(scene.empty * unit.perKg)
}

/** Los discos de [weightKg] en la unidad del usuario; si no cuadra, lo más cercano por debajo. */
fun plateLoad(
    weightKg: Double?, barKg: Double?, scene: PlateScene, unit: WeightUnit, available: List<Double>,
): PlateLoad? {
    if (weightKg == null) return null
    val weight = cents(weightKg * unit.perKg)
    val empty = emptyWeight(barKg, scene, unit)
    if (weight <= empty) return PlateLoad(emptyList(), empty, cents(weight - empty))
    return BodyCalc.plates(weight, empty, available, scene.sides.coerceAtLeast(1))
}

/** "2 × 20 + 10". */
fun perSideText(discs: List<Double>): String =
    discs.groupBy { it }.entries.joinToString(" + ") { (size, all) ->
        if (all.size == 1) Fmt.num(size) else "${all.size} × ${Fmt.num(size)}"
    }.ifEmpty { "Sin discos" }

/** Como [perSideText], diciendo "por lado" cuando se cargan dos. */
fun PlateScene.loadText(load: PlateLoad): String =
    perSideText(load.perSide) + if (sides > 1 && load.perSide.isNotEmpty()) " por lado" else ""
