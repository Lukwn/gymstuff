package dev.appgym

import dev.appgym.domain.Muscle
import dev.appgym.ui.components.MuscleFigure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleFigureTest {
    @Test
    fun `todos los músculos tienen zona en el muñeco`() =
        assertEquals(Muscle.entries.toSet(), MuscleFigure.front.muscles.keys + MuscleFigure.back.muscles.keys)

    @Test
    fun `la insignia encuentra cada músculo en su lado`() = Muscle.entries.forEach {
        val side = if (it in MuscleFigure.seenFromBack) MuscleFigure.back else MuscleFigure.front
        assertTrue(it.name, it in side.muscles)
    }
}
