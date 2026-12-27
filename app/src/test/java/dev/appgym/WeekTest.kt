package dev.appgym

import dev.appgym.domain.Effort
import dev.appgym.domain.Metric
import dev.appgym.domain.Muscle
import dev.appgym.domain.UserGoal
import dev.appgym.domain.VarietyKind
import dev.appgym.domain.WeekKind
import dev.appgym.domain.WeekMetric
import dev.appgym.domain.WeekStory
import dev.appgym.domain.WeekTip
import dev.appgym.domain.WeightChange
import dev.appgym.domain.Weighing
import dev.appgym.domain.weekSteps
import dev.appgym.domain.weekSummary
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekTest {
    private val monday = TestWeek().start

    /** [days] días con [steps] pasos en la semana de hace [week]. */
    private fun walked(week: Int, steps: Long, days: Int = 7) =
        (0 until days).associate { monday.minusWeeks(week.toLong()).plusDays(it.toLong()) to steps }

    @Test
    fun `los pasos de la semana son la media de los días con datos`() {
        val data = walked(0, 6000, days = 3) + (monday.plusDays(5) to 10_000L)
        val s = weekSteps(monday, data)!!
        assertEquals(7000L, s.average)
        assertEquals(7, s.days.size)
        assertEquals(listOf(6000L, 6000L, 6000L, null, null, 10_000L, null), s.days.map { it.steps })
        assertNull(weekSteps(monday, walked(0, 6000, days = 3)))
    }

    @Test
    fun `la media de pasos de antes pide dos semanas con datos suficientes`() {
        val now = walked(0, 9000)
        val one = weekSteps(monday, now + walked(1, 7000) + walked(2, 1000, days = 3))!!
        assertNull(one.usual)
        assertEquals(1, one.weeks)

        val two = weekSteps(monday, now + walked(1, 7000) + walked(2, 1000, days = 3) + walked(4, 8000, days = 4))!!
        assertEquals(7500L, two.usual)
        assertEquals(2, two.weeks)
    }

    @Test
    fun `los pasos posteriores a la semana o de hace más de cuatro no cuentan`() {
        val data = walked(0, 5000) + walked(1, 5000) + walked(2, 5000)
        assertEquals(weekSteps(monday, data), weekSteps(monday, data + walked(-1, 20_000) + walked(5, 20_000)))
    }

    @Test
    fun `los pasos añaden su historia sin cambiar titular ni consejo`() {
        val t = usual()
        val without = t.summary(UserGoal.HEALTH)
        val with = weekSummary(t.input(UserGoal.HEALTH).copy(steps = walked(0, 20_000) + walked(1, 100) + walked(2, 100)))!!
        assertNull(without.steps)
        assertTrue(WeekStory.STEPS !in without.stories)
        assertEquals(WeekStory.entries, with.stories)
        assertEquals(without.kind, with.kind)
        assertEquals(without.tip, with.tip)
    }

    private fun usual(days: Int = 3, count: Int = 3, now: Int = days) = TestWeek().apply {
        (4 downTo 1).forEach { week(it, days, count = count) }
        week(0, now, count = count)
    }

    @Test
    fun `sin entrenos esa semana no hay resumen`() {
        val t = TestWeek()
        t.week(1, 3)
        assertNull(weekSummary(t.input()))
    }

    @Test
    fun `primera y segunda semana no se comparan`() {
        val first = TestWeek().apply { week(0, 3) }.summary()
        assertEquals(WeekKind.FIRST, first.kind)
        assertNull(first.average)
        assertTrue(first.previous.isEmpty())
        assertEquals(WeekTip.FirstSteps, first.tip)

        val second = TestWeek().apply { week(1, 3); week(0, 3) }.summary()
        assertEquals(WeekKind.SECOND, second.kind)
        assertNull(second.average)
        assertEquals(WeekTip.FirstSteps, second.tip)
    }

    @Test
    fun `tras un parón está de vuelta hasta juntar dos semanas`() {
        val t = TestWeek()
        t.week(6, 3)
        t.week(5, 3)
        t.week(0, 2)
        val back = t.summary()
        assertEquals(WeekKind.BACK, back.kind)
        assertEquals(true, back.returnedThisWeek)
        // Del miércoles de hace cinco semanas al lunes de esta.
        assertEquals(33, back.breakDays)
        assertEquals(WeekTip.EaseBack(33), back.tip)
        assertNull(back.average)

        t.week(1, 3)
        val still = t.summary()
        assertEquals(WeekKind.BACK, still.kind)
        assertEquals(false, still.returnedThisWeek)
    }

    @Test
    fun `un parón dentro de la base deja solo las semanas desde la vuelta`() {
        val t = TestWeek()
        t.week(6, 3, count = 10)
        t.week(2, 2)
        t.week(1, 2)
        t.week(0, 2)
        val s = t.summary()
        assertEquals(2, s.previous.size)
        assertEquals(2.0, s.average!!.days, 0.0)
        assertEquals(WeekKind.USUAL, s.kind)
    }

    @Test
    fun `las semanas vacías cuentan en la media`() {
        val t = TestWeek()
        t.week(4, 3)
        t.add(t.session(3, 6), t.bench, 3, 80.0, 6.0)
        t.add(t.session(1, 0), t.bench, 3, 80.0, 6.0)
        t.week(0, 3)
        val s = t.summary()
        assertEquals(4, s.previous.size)
        assertEquals(0.0, s.previous[2].days, 0.0)
        assertEquals(5.0 / 4, s.average!!.days, 0.0)
    }

    @Test
    fun `fuerte, en tu línea y floja`() {
        assertEquals(WeekKind.STRONG, usual(now = 4).summary().kind)
        assertEquals(WeekKind.USUAL, usual().summary().kind)
        val soft = usual(now = 1).summary()
        assertEquals(WeekKind.SOFT, soft.kind)
        assertEquals(WeekTip.Return(3), soft.tip)
    }

    @Test
    fun `cumplir los días propuestos no baja el componente de días`() {
        // Tres días donde solía haber cuatro: 0,75 sin objetivo de días; cumpliéndolo cuenta 1.
        val t = usual(days = 4, now = 3)
        assertEquals(WeekKind.SOFT, t.summary().kind)
        assertEquals(WeekKind.USUAL, t.summary(weeklyDays = 3).kind)
    }

    @Test
    fun `en fuerza una marca de 1RM salva la semana`() {
        val t = usual()
        t.sets.removeAll { it.date >= t.start }
        t.sessions.removeAll { it.date >= t.start }
        t.add(t.session(0), t.bench, 1, 85.0, 6.0)
        val s = t.summary(UserGoal.STRENGTH)
        assertEquals(1, s.marks.size)
        assertEquals(WeekKind.USUAL, s.kind)
        assertEquals(WeekKind.SOFT, t.summary(UserGoal.HYPERTROPHY).kind)
    }

    @Test
    fun `básicos destacados y marcas`() {
        val t = TestWeek()
        (3 downTo 1).forEach { w ->
            val id = t.session(w)
            t.add(id, t.bench, 3, 80.0, 5.0)
            t.add(id, t.squat, 4, 100.0, 5.0)
            t.add(id, t.pullup, 3, reps = 8.0)
        }
        val id = t.session(0)
        t.add(id, t.bench, 3, 80.0, 6.0)
        t.add(id, t.squat, 4, 110.0, 5.0)
        t.add(id, t.pullup, 3, reps = 9.0)
        val s = t.summary(UserGoal.STRENGTH)
        assertEquals("Sentadilla", s.lifts.first().name)
        assertEquals(1.1, s.lifts.first().ratio, 1e-9)
        assertEquals(2, s.lifts.size)
        assertEquals(listOf("Sentadilla", "Press de banca", "Dominadas").toSet(), s.marks.map { it.name }.toSet())
        assertEquals(Metric.REPS, s.marks.first { it.name == "Dominadas" }.metric)
        assertEquals(5.0, s.marks.first { it.name == "Press de banca" }.previous.reps!!, 0.0)
    }

    @Test
    fun `una marca pide dos sesiones anteriores`() {
        val t = TestWeek()
        t.week(1, 1)
        t.week(0, 1, kg = 90.0)
        assertTrue(t.summary().marks.isEmpty())
    }

    @Test
    fun `serie pesada desde el 80 por ciento del mejor 1RM y por grupos`() {
        val t = TestWeek()
        val id = t.session(0)
        t.add(id, t.bench, 1, 100.0, 1.0)
        t.add(id, t.bench, 1, 80.0, 1.0)
        t.add(id, t.bench, 1, 79.0, 1.0)
        t.add(id, t.bench, 2, 90.0, 1.0, group = 1)
        t.add(id, t.bench, 1, 100.0, 1.0, effort = Effort.WARMUP.value)
        assertEquals(3.0, t.summary().current.heavy, 0.0)
        assertEquals(4.0, t.summary().current.series, 0.0)
    }

    @Test
    fun `el 1RM de hace más de doce semanas no cuenta para las pesadas`() {
        val t = TestWeek()
        t.add(t.session(12), t.bench, 1, 200.0, 1.0)
        t.add(t.session(0), t.bench, 1, 100.0, 1.0)
        assertEquals(1.0, t.summary().current.heavy, 0.0)
    }

    @Test
    fun `músculo rezagado, el consejo y sus historias`() {
        val t = TestWeek()
        (4 downTo 1).forEach { w ->
            val id = t.session(w)
            t.add(id, t.bench, 6, 80.0, 6.0)
            t.add(id, t.pulldown, 12, 60.0, 8.0)
        }
        val id = t.session(0)
        t.add(id, t.bench, 6, 80.0, 6.0)
        t.add(id, t.pulldown, 6, 60.0, 8.0)
        val s = t.summary(UserGoal.HYPERTROPHY, weeklyDays = 1)
        assertEquals(Muscle.LATS, s.lagging.single().muscle)
        assertEquals(12.0, s.lagging.single().average!!, 0.0)
        assertEquals(WeekStory.entries - WeekStory.STEPS, s.stories)
        // La semana es floja: el consejo es volver a lo de siempre.
        assertEquals(WeekKind.SOFT, s.kind)
        t.add(id, t.bench, 6, 80.0, 6.0)
        assertEquals(WeekTip.Lagging(Muscle.LATS, 6.0, 12.0, 3), t.summary(UserGoal.HYPERTROPHY).tip)
    }

    @Test
    fun `demasiadas series piden aflojar`() {
        val t = usual()
        t.add(1L + 12, t.bench, 20, 80.0, 6.0)
        assertEquals(WeekTip.EaseOff(29, 9.0), t.summary(UserGoal.HYPERTROPHY).tip)
        assertEquals(WeekTip.KeepGoing(3), usual().summary(UserGoal.HYPERTROPHY).tip)
    }

    @Test
    fun `fuerza estancada tres semanas`() {
        val s = usual().summary(UserGoal.STRENGTH)
        assertEquals(WeekTip.Stalled("Press de banca", 96.0, 80.0, 6), s.tip)
    }

    @Test
    fun `menos series pesadas que de costumbre`() {
        val t = TestWeek()
        listOf(3 to 95.0, 2 to 98.0, 1 to 102.0).forEach { (w, kg) -> t.week(w, 3, kg = kg, reps = 3.0) }
        t.week(0, 3, kg = 20.0)
        t.add(t.sessions.last().workoutId, t.bench, 2, 105.0, 3.0)
        assertEquals(WeekTip.MoreHeavy(2, 9.0), t.summary(UserGoal.STRENGTH).tip)
    }

    @Test
    fun `al bajar de peso se cuida la fuerza`() {
        val t = TestWeek()
        (4 downTo 1).forEach { t.week(it, 3, kg = 100.0) }
        t.week(0, 3, kg = 90.0)
        assertEquals(WeekTip.KeepStrength, t.summary(UserGoal.WEIGHT_LOSS).tip)
        assertEquals(WeekTip.Again(3, true), usual().summary(UserGoal.WEIGHT_LOSS).tip)
    }

    @Test
    fun `en salud falta un tipo de trabajo`() {
        val s = usual().summary(UserGoal.HEALTH)
        assertEquals(WeekTip.Missing(VarietyKind.CORE), s.tip)
        assertEquals(1, s.types)
        assertEquals(1, s.lastWeekTypes)

        val all = usual()
        val id = all.sessions.last().workoutId
        all.add(id, all.plank, sec = 60)
        all.add(id, all.squat, 1, 80.0, 6.0)
        all.add(id, all.pulldown, 1, 60.0, 8.0)
        all.add(id, all.run, sec = 600)
        val full = all.summary()
        assertEquals(5, full.types)
        assertEquals(600L, full.variety.first { it.kind == VarietyKind.CARDIO }.cardioSec)
        assertEquals(1, full.variety.first { it.kind == VarietyKind.LEGS }.series)
        assertEquals(WeekTip.Again(3, false), full.tip)
    }

    @Test
    fun `peso en sus cuatro tendencias`() {
        fun change(previous: Double, current: Double) = TestWeek().let { t ->
            t.week(0, 1)
            t.weights += Weighing(t.date(1), previous)
            t.weights += Weighing(t.date(0, 1), current)
            t.summary(UserGoal.WEIGHT_LOSS).weight!!.change
        }
        assertEquals(WeightChange.SAME, change(80.0, 79.8))
        assertEquals(WeightChange.DOWN, change(80.0, 79.5))
        assertEquals(WeightChange.DOWN_FAST, change(80.0, 79.0))
        assertEquals(WeightChange.UP, change(80.0, 80.5))
    }

    @Test
    fun `la tendencia se reparte entre las semanas sin dato`() {
        val t = TestWeek()
        t.week(0, 1)
        t.weights += Weighing(t.date(3), 80.0)
        t.weights += Weighing(t.date(0), 78.8)
        val weight = t.summary(UserGoal.WEIGHT_LOSS).weight!!
        assertEquals(WeightChange.DOWN, weight.change)
        assertEquals(5, weight.weeks.size)
        assertEquals(1, weight.count)
    }

    @Test
    fun `sin datos de peso no hay historia de peso`() {
        val t = TestWeek()
        t.week(0, 1)
        assertNull(t.summary(UserGoal.WEIGHT_LOSS).weight)
        t.weights += Weighing(t.date(0), 80.0)
        assertNull(t.summary(UserGoal.WEIGHT_LOSS).weight)
        t.weights += Weighing(t.date(1), 80.0)
        t.weights.removeAt(0)
        val s = t.summary(UserGoal.WEIGHT_LOSS)
        assertNull(s.weight)
        assertTrue(WeekStory.LEAD !in s.stories && WeekStory.SECOND !in s.stories)
    }

    @Test
    fun `sin objetivo se resume como salud`() {
        val s = usual().summary(null)
        assertEquals(WeekMetric.MINUTES, s.metric)
        assertEquals(WeekStory.entries - WeekStory.STEPS, s.stories)
        assertEquals(5, s.grid.size)
        assertEquals(3, s.grid.last().days.size)
    }

    @Test
    fun `métrica de cada objetivo`() {
        assertEquals(WeekMetric.HEAVY, usual().summary(UserGoal.STRENGTH).metric)
        assertEquals(WeekMetric.SERIES, usual().summary(UserGoal.HYPERTROPHY).metric)
        assertEquals(WeekMetric.DAYS, usual().summary(UserGoal.WEIGHT_LOSS).metric)
        val t = TestWeek().apply { week(0, 1, kg = null) }
        assertEquals(WeekMetric.SERIES, t.summary(UserGoal.STRENGTH).metric)
    }

    @Test
    fun `semanas seguidas llegando a los días`() {
        assertEquals(5, usual().summary(UserGoal.HEALTH, weeklyDays = 3).streak)
        assertEquals(0, usual().summary(UserGoal.HEALTH, weeklyDays = 4).streak)
    }

    @Test
    fun `lo posterior a la semana no cambia el resumen`() {
        val t = usual()
        t.weights += Weighing(t.date(1), 80.0)
        t.weights += Weighing(t.date(0), 79.0)
        val before = UserGoal.entries.map { t.summary(it) }
        t.week(-1, 5, kg = 200.0, count = 10)
        t.add(t.session(-3), t.run, sec = 900)
        t.weights += Weighing(t.date(-1), 60.0)
        assertEquals(before, UserGoal.entries.map { t.summary(it) })
    }

    @Test
    fun `semanas que empiezan en domingo`() {
        val t = TestWeek(LocalDate.of(2026, 12, 13))
        (2 downTo 1).forEach { t.week(it, 2) }
        t.week(0, 2)
        t.add(t.session(0, 6), t.bench, 1, 80.0, 6.0)
        val s = t.summary()
        assertNotNull(s.average)
        assertEquals(3.0, s.current.days, 0.0)
        assertEquals(LocalDate.of(2026, 12, 13), s.grid.last().start)
    }
}
