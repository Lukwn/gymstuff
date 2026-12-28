package dev.appgym.ui.figure

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow

/**
 * El giro de una figura: entra desde un lado, se para un momento y sigue sola despacio. Al arrastrarla obedece al dedo y
 * conserva el impulso. Con [calm] (animaciones quitadas) solo se mueve con el dedo.
 */
internal class Spin(private val calm: Boolean, private val pair: Boolean) {
    var turn = if (calm) 0f else -0.7f
        private set
    private var speed = 0f
    private var entering = !calm
    private var held = 0f
    private var still = 0f
    private var dragging = false

    /** Si quedan movimientos por delante sin que nadie la toque. */
    val moving: Boolean get() = dragging || !calm || abs(speed) > 0.02f

    fun drag(radians: Float) {
        dragging = true
        entering = false
        turn += radians
    }

    fun release(radiansPerSecond: Float) {
        dragging = false
        speed = radiansPerSecond.coerceIn(-12f, 12f)
        still = 1.6f
        held = 0f
    }

    fun advance(seconds: Float) {
        if (dragging) return
        if (entering) {
            turn -= turn * (1 - exp(-seconds * 3.2f))
            if (abs(turn) < 0.01f) {
                entering = false
                still = 1.5f
                held = 0f
            }
            return
        }
        held += seconds
        speed *= exp(-seconds * 4)
        if (held < still) turn += speed * seconds
        else if (!calm) {
            // Sola, se entretiene en el lado con más trabajo; con los dos a la vista no hace falta.
            val pace = if (pair) 0.5f else 0.5f - 0.3f * max(0f, cos(turn)).pow(6)
            turn += seconds * pace * ((held - still) / 0.9f).coerceAtMost(1f)
        }
        if (abs(turn) > 2 * PI) turn = (turn % (2 * PI)).toFloat()
    }
}

/** Una figura en pantalla. La toca la interfaz y la lee el hilo de dibujo. */
internal class LiveFigure(val density: Float, calm: Boolean, pair: Boolean) {
    private val spin = Spin(calm, pair)
    private var look: FigureLook? = null
    private var visible = true
    private var dirty = true
    private var last = 0L

    @get:Synchronized
    val turn: Float get() = spin.turn

    @get:Synchronized
    val moving: Boolean get() = visible && spin.moving

    @Synchronized
    fun show(value: FigureLook) {
        if (look == value) return
        look = value
        dirty = true
    }

    @Synchronized
    fun visible(value: Boolean) {
        visible = value
        last = 0L
    }

    @Synchronized
    fun drag(radians: Float) {
        spin.drag(radians)
        dirty = true
    }

    @Synchronized
    fun release(radiansPerSecond: Float) = spin.release(radiansPerSecond)

    /** Al recuperar la superficie hay que volver a dibujar aunque nada haya cambiado. */
    @Synchronized
    fun refresh() {
        dirty = true
    }

    /** Avanza hasta [now] y dice qué dibujar; null si sigue igual que en el fotograma anterior. */
    @Synchronized
    fun step(now: Long): FigureLook? {
        val moved = moving
        if (moved) spin.advance(if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f))
        last = if (moved) now else 0L
        if (!moved && !dirty) return null
        dirty = false
        return look
    }
}
