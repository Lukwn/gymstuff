package dev.appgym

import dev.appgym.domain.DaySteps
import dev.appgym.domain.UserGoal
import dev.appgym.domain.WeekKind
import dev.appgym.domain.WeekSteps
import dev.appgym.domain.WeekTip
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.Weighing
import dev.appgym.domain.Muscle
import dev.appgym.domain.adviceText
import dev.appgym.domain.coverReason
import dev.appgym.domain.headline
import dev.appgym.domain.leadText
import dev.appgym.domain.leadTitle
import dev.appgym.domain.secondText
import dev.appgym.domain.secondTitle
import dev.appgym.domain.shareFigures
import dev.appgym.domain.stepsText
import dev.appgym.domain.stepsTitle
import dev.appgym.domain.weekAverageText
import dev.appgym.domain.weekRangeLong
import dev.appgym.domain.weekRangeShort
import dev.appgym.domain.weekRows
import dev.appgym.domain.weekTitle
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class WeekTextTest {
    private fun usual(now: Int = 3) = TestWeek().apply {
        (4 downTo 1).forEach { week(it, 3) }
        week(0, now)
    }

    private fun steps(average: Long, usual: Long?, vararg days: Long?): WeekSteps {
        val monday = LocalDate.of(2026, 12, 14)
        return WeekSteps(days.mapIndexed { i, n -> DaySteps(monday.plusDays(i.toLong()), n) }, average, usual, 3)
    }

    @Test
    fun `título de los pasos frente a la media`() {
        assertEquals("Más pasos\nque de costumbre", stepsTitle(steps(10_600, 10_000)))
        assertEquals("Los pasos\nde siempre", stepsTitle(steps(10_500, 10_000)))
        assertEquals("Los pasos\nde siempre", stepsTitle(steps(9_500, 10_000)))
        assertEquals("Menos pasos\nque de costumbre", stepsTitle(steps(9_400, 10_000)))
        assertEquals("Lo que\nhas andado", stepsTitle(steps(9_400, null)))
    }

    @Test
    fun `texto de los pasos`() {
        assertEquals(
            "Tu media de las 3 semanas de antes es de 7.300 al día. El sábado fue el día que más: 12.300.",
            stepsText(steps(8000, 7300, 7000, 7000, 7000, 7000, 7000, 12_300, 7000)),
        )
        assertEquals(
            "El martes fue el día que más: 9.000. Con datos de 5 días.",
            stepsText(steps(6000, null, 5000, 9000, null, 5000, 5000, 6000, null)),
        )
    }

    @Test
    fun `rango de fechas`() {
        assertEquals("Del 14 al 20 de diciembre", weekRangeLong(LocalDate.of(2026, 12, 14)))
        assertEquals("Del 28 de diciembre al 3 de enero", weekRangeLong(LocalDate.of(2026, 12, 28)))
        assertEquals("14–20 dic", weekRangeShort(LocalDate.of(2026, 12, 14)))
    }

    @Test
    fun `motivo de la portada`() {
        assertEquals("Cuatro días y 12 series. Sueles hacer tres y nueve.", coverReason(usual(4).summary()))
        assertEquals("Tres días y nueve series, lo que haces normalmente.", coverReason(usual().summary()))
        assertEquals(
            "Un día y tres series, menos que tu media. Una semana suelta no cambia nada.",
            coverReason(usual(1).summary()),
        )
        assertEquals(
            "Un día y una serie. Con un par de semanas más podrás comparar.",
            coverReason(TestWeek().apply { week(0, 1, count = 1) }.summary()),
        )
        val back = TestWeek().apply { week(5, 1); week(0, 2) }.summary()
        assertEquals(
            "Dos días tras cinco semanas de parón. Esta semana no se compara con las de antes.",
            coverReason(back),
        )
        assertEquals("De vuelta", headline(WeekKind.BACK))
    }

    @Test
    fun `tu semana, con media o sin ella`() {
        val s = usual(4).summary(UserGoal.WEIGHT_LOSS)
        assertEquals("Cuatro días,\nuno más", weekTitle(s))
        assertEquals("Tu media: 3 días", weekAverageText(s))
        assertEquals("Más series\nque de costumbre", weekTitle(usual(4).summary(UserGoal.HYPERTROPHY)))
        assertEquals("Más tiempo\nen marcha", weekTitle(usual(4).summary()))

        val first = TestWeek().apply { week(0, 1) }.summary(UserGoal.HYPERTROPHY)
        assertEquals("Lo que\nhas hecho", weekTitle(first))
        assertNull(weekAverageText(first))
        assertNull(weekRows(first, WeightUnit.KG).first().average)
    }

    @Test
    fun `cifras en libras`() {
        val s = usual().summary(UserGoal.HYPERTROPHY)
        assertEquals("9.524 lb", weekRows(s, WeightUnit.LB)[1].value)
        assertEquals("lb movidos", shareFigures(s, WeightUnit.LB)[2].label)
        val strength = usual().summary(UserGoal.STRENGTH)
        assertEquals("Igual que tu media de 1RM estimado, con 176,37\u00A0lb\u00A0×\u00A06.", leadText(strength, WeightUnit.LB))
    }

    @Test
    fun `consejos`() {
        val stalled = WeekTip.Stalled("Peso muerto", 150.0, 125.0, 6)
        val detail = adviceText(stalled, WeightUnit.KG).detail
        assertEquals("Prueba con 125 kg × 7 la próxima vez, una repetición más que la última.", detail)
        assertEquals("Lleva tres semanas en 150 kg de 1RM estimado.", adviceText(stalled, WeightUnit.KG).phrase)
        val top = WeekTip.Stalled("Peso muerto", 150.0, 45.3592370, 12)
        assertEquals(
            "Prueba con 105 lb × 12 la próxima vez, un poco más de peso con las mismas repeticiones.",
            adviceText(top, WeightUnit.LB).detail,
        )
        val lagging = adviceText(WeekTip.Lagging(Muscle.LATS, 6.0, 12.0, 3), WeightUnit.KG)
        assertEquals("Más\ndorsales", lagging.title)
        assertEquals("Dorsales: 6 series, sueles hacer 12.", lagging.phrase)
        assertEquals("Sueles hacer un día.", adviceText(WeekTip.Return(1), WeightUnit.KG).phrase)
        assertEquals("Llevabas 20 días sin entrenar.", adviceText(WeekTip.EaseBack(20), WeightUnit.KG).phrase)
    }

    @Test
    fun `rezagados`() {
        fun lats(now: Int): String {
            val t = TestWeek()
            (2 downTo 1).forEach { t.add(t.session(it), t.pulldown, 10, 60.0, 8.0) }
            val id = t.session(0)
            t.add(id, t.bench, 1, 80.0, 6.0)
            t.add(id, t.pulldown, now, 60.0, 8.0)
            return secondTitle(t.summary(UserGoal.HYPERTROPHY))
        }
        assertEquals("Dorsales,\nsin series", lats(0))
        assertEquals("Dorsales,\na la mitad", lats(5))
        assertEquals("Dorsales,\npor debajo", lats(2))
    }

    @Test
    fun `peso y fuerza al bajar de peso`() {
        val t = usual()
        t.weights += Weighing(t.date(1), 80.0)
        t.weights += Weighing(t.date(0), 79.0)
        val s = t.summary(UserGoal.WEIGHT_LOSS)
        assertEquals("Tu peso\nha bajado", leadTitle(s))
        assertEquals(
            "La media de esta semana, con una pesada. Va rápido; parte suele ser agua. " +
                "Ir más despacio ayuda a conservar la fuerza.",
            leadText(s, WeightUnit.KG),
        )
        assertEquals("Tu fuerza\nse mantiene", secondTitle(s))
        assertEquals("1RM estimado. Mantenerlo mientras bajas de peso es buena señal.", secondText(s))
    }

    @Test
    fun `compartir nunca lleva el peso corporal`() {
        val t = usual()
        t.weights += Weighing(t.date(1), 71.3)
        t.weights += Weighing(t.date(0), 71.3)
        val figures = shareFigures(t.summary(UserGoal.WEIGHT_LOSS), WeightUnit.KG)
        assertEquals(3, figures.size)
        assertFalse(figures.any { "71" in it.value || it.label == "kg" })
        val single = TestWeek().apply { week(0, 1, count = 1) }.summary(UserGoal.WEIGHT_LOSS)
        assertEquals(listOf("día", "serie", "minutos"), shareFigures(single, WeightUnit.KG).map { it.label })
    }

    @Test
    fun `regularidad y variedad`() {
        val s = usual().summary(UserGoal.HEALTH, weeklyDays = 3)
        assertEquals("días esta\nsemana", leadTitle(s))
        assertEquals("Te propusiste tres. Llevas cinco semanas seguidas llegando.", leadText(s, WeightUnit.KG))
        assertEquals("Uno de los cinco tipos de trabajo, como la semana pasada.", secondText(s))
    }
}
