package dev.appgym.ui.figure

import androidx.compose.ui.graphics.Color
import dev.appgym.domain.Muscle
import dev.appgym.domain.Physique
import kotlin.math.PI
import kotlin.math.ceil

/** Qué trozo de la figura se ve, en cm: [height] de alto centrado en [x], [y] (los pies están en 0). [yaw] 0 es de frente. */
internal data class FigureCamera(val y: Float, val height: Float, val yaw: Float, val x: Float = 0f)

/** Todo lo que decide una imagen de la figura. Con varias [cameras], una al lado de otra. */
internal data class FigureLook(
    val physique: Physique,
    val cameras: List<FigureCamera>,
    val muscles: Map<Muscle, Color>,
    /** Manos, pies y articulaciones. */
    val skin: Color,
    /** Músculos sin color propio. */
    val idle: Color,
    /** Grosor de las líneas de dentro y del contorno, en dp. */
    val line: Float = 1f,
    val outline: Float = 1.35f,
)

private const val BACK = PI.toFloat()

internal object Framing {
    val whole = FigureCamera(y = 79f, height = 172f, yaw = 0.42f)
    val legs = FigureCamera(y = 55f, height = 112f, yaw = 0.38f)
    private val chest = FigureCamera(y = 127f, height = 84f, yaw = 0.35f)
    private val back = FigureCamera(y = 128f, height = 84f, yaw = BACK - 0.25f)
    /** Medio cuerpo, con sitio para que quepan los dos lados. */
    private val torso = FigureCamera(y = 120f, height = 104f, yaw = 0.35f)

    private val lower = setOf(Muscle.QUADRICEPS, Muscle.GLUTES, Muscle.HAMSTRINGS, Muscle.CALVES, Muscle.ADDUCTORS, Muscle.ABDUCTORS)

    /** Cuánto se ve cada músculo por detrás. */
    private val behind = mapOf(
        Muscle.GLUTES to 1f, Muscle.HAMSTRINGS to 1f, Muscle.CALVES to 0.7f, Muscle.LATS to 0.9f, Muscle.MIDDLE_BACK to 1f,
        Muscle.LOWER_BACK to 1f, Muscle.TRAPS to 0.8f, Muscle.TRICEPS to 0.8f, Muscle.SHOULDERS to 0.4f,
    )

    /**
     * La zona y el lado con más trabajo: tren inferior, medio cuerpo o entera. El cuerpo entero sale siempre por los dos
     * lados; lo demás, por el que más se ve salvo con [both].
     */
    fun of(load: Map<Muscle, Double>, both: Boolean = false): List<FigureCamera> {
        val weights = load.mapValues { it.value * it.value }
        val total = weights.values.sum()
        if (total <= 0.0) return pair(whole)
        val low = weights.filterKeys { it in lower }.values.sum() / total
        val rear = weights.entries.sumOf { (m, w) -> w * (behind[m] ?: 0f) } / total > 0.5
        return when {
            low > 0.85 -> legs.copy(yaw = if (rear) BACK - legs.yaw else legs.yaw).let { if (both) pair(it) else listOf(it) }
            low >= 0.1 -> pair(whole)
            both -> pair(torso)
            else -> listOf(if (rear) back else chest)
        }
    }

    fun pair(camera: FigureCamera) = listOf(camera, camera.copy(yaw = camera.yaw + BACK))

    /** De cerca, un solo músculo: para las insignias. */
    fun closeUp(muscle: Muscle): FigureCamera = when (muscle) {
        Muscle.CHEST -> FigureCamera(138f, 44f, 0.25f)
        Muscle.LATS -> FigureCamera(126f, 56f, BACK - 0.35f)
        Muscle.MIDDLE_BACK -> FigureCamera(136f, 48f, BACK - 0.2f)
        Muscle.LOWER_BACK -> FigureCamera(112f, 46f, BACK - 0.2f)
        Muscle.TRAPS -> FigureCamera(140f, 44f, BACK - 0.2f)
        Muscle.SHOULDERS -> FigureCamera(139f, 38f, 0.7f, x = 8f)
        Muscle.BICEPS -> FigureCamera(125f, 38f, 0.35f, x = 20f)
        Muscle.TRICEPS -> FigureCamera(126f, 38f, BACK - 0.45f, x = -20f)
        Muscle.FOREARMS -> FigureCamera(103f, 42f, 0.35f, x = 23f)
        Muscle.ABDOMINALS -> FigureCamera(117f, 48f, 0.25f)
        Muscle.QUADRICEPS -> FigureCamera(78f, 58f, 0.35f)
        Muscle.HAMSTRINGS -> FigureCamera(70f, 54f, BACK - 0.3f)
        Muscle.GLUTES -> FigureCamera(95f, 46f, BACK - 0.35f)
        Muscle.CALVES -> FigureCamera(34f, 56f, BACK - 0.35f)
        Muscle.ADDUCTORS -> FigureCamera(82f, 48f, 0.1f)
        Muscle.ABDUCTORS -> FigureCamera(98f, 46f, 1.1f)
        Muscle.NECK -> FigureCamera(148f, 36f, 0.3f)
    }
}

/** Escalón de color de [value] frente a [max], el músculo con más trabajo: cuatro cuartos, de 0 a 3. */
fun loadStep(value: Double, max: Double): Int =
    if (max <= 0.0) 0 else (ceil(value / max * 4 - 1e-9).toInt() - 1).coerceIn(0, 3)
