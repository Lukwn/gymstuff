package dev.appgym

import dev.appgym.domain.Muscle
import dev.appgym.ui.figure.Framing
import dev.appgym.ui.figure.Spin
import dev.appgym.ui.figure.loadStep
import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FigureTest {
    @Test
    fun `el color compara con el músculo que más ha trabajado`() {
        assertEquals(listOf(3, 3, 2, 2, 1, 1, 0), listOf(5.0, 4.0, 3.5, 3.0, 2.5, 1.5, 0.5).map { loadStep(it, 5.0) })
        // Con pocas series también hay un rojo: es relativo a la sesión.
        assertEquals(3, loadStep(1.0, 1.0))
        assertEquals(0, loadStep(1.0, 0.0))
    }

    @Test
    fun `una sesión de cuerpo entero se ve por los dos lados`() {
        val cameras = Framing.of(mapOf(Muscle.QUADRICEPS to 5.0, Muscle.CHEST to 5.0, Muscle.LATS to 3.0))
        assertEquals(2, cameras.size)
        assertEquals(PI.toFloat(), cameras[1].yaw - cameras[0].yaw, 1e-4f)
    }

    @Test
    fun `la pierna encuadra el tren inferior y la espalda sale de espaldas`() {
        val legs = Framing.of(mapOf(Muscle.QUADRICEPS to 7.0, Muscle.CALVES to 2.0)).single()
        assertTrue(legs.y < 80 && abs(legs.yaw) < PI / 2)
        val back = Framing.of(mapOf(Muscle.LATS to 6.0, Muscle.BICEPS to 3.0)).single()
        assertTrue(back.y > 100 && back.yaw > PI / 2)
        assertEquals(2, Framing.of(mapOf(Muscle.LATS to 6.0), both = true).size)
    }

    @Test
    fun `cada músculo tiene su insignia`() = Muscle.entries.forEach { assertTrue(it.name, Framing.closeUp(it).height > 0) }

    @Test
    fun `entra girando, se para y sigue sola`() {
        val spin = Spin(calm = false, pair = true)
        repeat(130) { spin.advance(0.016f) }
        assertEquals(0f, spin.turn, 0.02f)
        repeat(200) { spin.advance(0.016f) }
        assertTrue(spin.turn > 0.3f)
    }

    @Test
    fun `sin animaciones solo la mueve el dedo`() {
        val spin = Spin(calm = true, pair = false)
        repeat(300) { spin.advance(0.016f) }
        assertEquals(0f, spin.turn, 0f)
        assertFalse(spin.moving)
        spin.drag(0.5f)
        spin.release(0f)
        assertEquals(0.5f, spin.turn, 1e-6f)
        assertFalse(spin.moving)
    }
}
