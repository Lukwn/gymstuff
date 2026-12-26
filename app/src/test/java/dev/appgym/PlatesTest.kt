package dev.appgym

import dev.appgym.data.repo.AppSettings
import dev.appgym.domain.Illustrations
import dev.appgym.domain.PlateAxis
import dev.appgym.domain.PlateIndex
import dev.appgym.domain.PlateScene
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.emptyWeight
import dev.appgym.domain.loadText
import dev.appgym.domain.perSideText
import dev.appgym.domain.plateLoad
import dev.appgym.domain.pointAt
import dev.appgym.domain.spriteKey
import dev.appgym.domain.stack
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatesTest {
    private val kg = AppSettings().platesKg
    private val lb = AppSettings().platesLb
    private val axis = PlateAxis(
        near = true, length = 0.13, step = 0.1, points = List(12) { listOf(it * 0.1, 0.5, 1.0) },
        ref = listOf(0.0, 0.0, 1.0), rim = listOf(0.0, 0.0, 0.0, 0.0), parts = emptyMap(),
    )
    private val thickness = mapOf("25" to .064, "20" to .052, "15" to .046, "10" to .042, "5" to .034, "2.5" to .028, "1.25" to .022)

    private fun scene(empty: Double, sides: Int = 2) =
        PlateScene(empty, bar = empty > 0, base = emptyList(), axes = List(sides) { axis })

    private fun load(weight: Double?, empty: Double = 20.0, barKg: Double? = null, sides: Int = 2) =
        plateLoad(weight, barKg, scene(empty, sides), WeightUnit.KG, kg)

    @Test
    fun `reparte lo que pasa de la barra entre los dos lados, sin discos de 25`() {
        assertEquals(listOf(20.0, 20.0, 10.0), load(120.0)!!.perSide)
        assertEquals(listOf(20.0, 15.0), load(70.0, empty = 0.0)!!.perSide)
        assertEquals(listOf(20.0, 20.0, 20.0, 10.0), load(70.0, empty = 0.0, sides = 1)!!.perSide)
    }

    @Test
    fun `sin llegar a la barra no hay discos`() {
        val below = load(15.0)!!
        assertTrue(below.below && below.perSide.isEmpty())
        assertEquals(20.0, below.total, 1e-9)
        assertTrue(load(20.0)!!.let { it.exact && it.perSide.isEmpty() })
        assertTrue(load(0.0, empty = 0.0)!!.let { it.exact && it.perSide.isEmpty() })
        assertNull(load(null))
    }

    @Test
    fun `si no cuadra, lo más cercano por debajo`() {
        val load = load(63.0)!!
        assertEquals(listOf(20.0, 1.25), load.perSide)
        assertEquals(62.5, load.total, 1e-9)
        assertEquals(0.5, load.missing, 1e-9)
    }

    @Test
    fun `lo que pesa sin discos lo dice el ejercicio o la ilustración`() {
        assertEquals(listOf(25.0, 5.0), plateLoad(60.0, 0.0, scene(20.0), WeightUnit.KG, listOf(25.0, 5.0))!!.perSide)
        assertEquals(45.0, emptyWeight(null, scene(20.0), WeightUnit.LB), 1e-9)
        assertEquals(25.0, emptyWeight(null, scene(10.0), WeightUnit.LB), 1e-9)
        assertEquals(0.0, emptyWeight(null, scene(0.0), WeightUnit.LB), 1e-9)
        assertEquals(35.0, emptyWeight(35 / WeightUnit.LB.perKg, scene(20.0), WeightUnit.LB), 1e-9)
    }

    @Test
    fun `en libras se carga con discos de libras`() {
        assertEquals(listOf(45.0, 45.0), plateLoad(225 / WeightUnit.LB.perKg, null, scene(20.0), WeightUnit.LB, lb)!!.perSide)
    }

    @Test
    fun `cada disco usa el dibujo de peso más parecido`() {
        assertEquals("20", spriteKey(45.0, WeightUnit.LB, thickness))
        assertEquals("25", spriteKey(55.0, WeightUnit.LB, thickness))
        assertEquals("15", spriteKey(35.0, WeightUnit.LB, thickness))
        assertEquals("1.25", spriteKey(0.5, WeightUnit.KG, thickness))
        assertEquals("2.5", spriteKey(2.5, WeightUnit.KG, thickness))
    }

    @Test
    fun `los discos que no caben se quedan fuera`() {
        val stack = axis.stack(listOf("20", "20", "20"), thickness)
        assertEquals(2, stack.discs.size)
        assertEquals(0.026, stack.discs[0].second, 1e-9)
        assertEquals(0.081, stack.discs[1].second, 1e-9)
        assertEquals(0.11, stack.end, 1e-9)
    }

    @Test
    fun `el punto del eje se interpola y no se sale`() {
        assertEquals(0.25, axis.pointAt(0.25)[0], 1e-9)
        assertEquals(0.0, axis.pointAt(-1.0)[0], 1e-9)
        assertEquals(1.0999, axis.pointAt(9.0)[0], 1e-9)
    }

    @Test
    fun `los discos en palabras`() {
        assertEquals("Sin discos", perSideText(emptyList()))
        assertEquals("2 × 20 + 2,5", perSideText(listOf(20.0, 20.0, 2.5)))
        assertEquals("20 + 10 por lado", scene(20.0).loadText(load(80.0)!!))
        assertEquals("2 × 20", scene(0.0, sides = 1).loadText(load(40.0, empty = 0.0, sides = 1)!!))
    }

    private val assets = File("src/main/assets")
    private val index by lazy { PlateIndex.parse(File(assets, "plates.json").readText()) }

    /** Ancho y alto de un WebP extendido, que es como salen las hojas. */
    private fun size(file: File): Pair<Int, Int>? {
        val head = file.inputStream().use { it.readNBytes(30) }
        if (head.size < 30 || String(head, 12, 4) != "VP8X") return null
        fun dimension(at: Int) = (0..2).sumOf { (head[at + it].toInt() and 0xff) shl (8 * it) } + 1
        return dimension(24) to dimension(27)
    }

    @Test
    fun `hay 24 escenas, cada una de una ilustración y con sus hojas`() {
        val art = Illustrations.parse(File(assets, "illustrations.json").readText())
        val ids = art.groups.flatMap { group -> group.items.map { it.id } }.toSet()
        assertEquals(24, index.scenes.size)
        assertEquals(emptySet<String>(), index.scenes.keys - ids)
        for ((id, scene) in index.scenes) {
            assertTrue(id, scene.sides in 1..2)
            val pieces = listOf(scene.base) + scene.axes.flatMap { it.parts.values }
            for ((suffix, offset) in listOf("" to 0, "_s" to 8)) {
                val file = File(assets, "plates/$id$suffix.webp")
                assertTrue(file.path, file.isFile)
                val (width, height) = size(file) ?: continue
                for (p in pieces.filter { it.size >= offset + 8 }) {
                    assertTrue(file.path, p[offset + 4] >= 0 && p[offset + 4] + p[offset + 6] <= width)
                    assertTrue(file.path, p[offset + 5] >= 0 && p[offset + 5] + p[offset + 7] <= height)
                }
            }
        }
    }

    @Test
    fun `la barra cuenta y el multipower no`() {
        assertEquals(20.0, index.scenes.getValue("seal_row").empty, 1e-9)
        val smith = index.scenes.filterKeys { it.startsWith("multipower_") }.values
        assertTrue(smith.isNotEmpty() && smith.all { it.empty == 0.0 })
        assertTrue(index.thickness.keys.containsAll(listOf("25", "20", "15", "10", "5", "2.5", "1.25")))
    }
}
