package dev.appgym

import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.Metric
import dev.appgym.domain.SetDiff
import dev.appgym.domain.SetTotals
import dev.appgym.domain.SetValues
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.blocks
import dev.appgym.domain.continuesGroup
import dev.appgym.domain.diffs
import dev.appgym.domain.matchSets
import dev.appgym.domain.meanGapSec
import dev.appgym.domain.otherSideNext
import dev.appgym.domain.setTotals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private data class ComparedSet(
    val name: String = "",
    override val weightKg: Double? = null,
    override val reps: Double? = null,
    override val timeSec: Int? = null,
    override val distanceM: Double? = null,
    override val effort: Int? = null,
    override val setGroup: Int? = null,
) : SetValues

class SetCompareTest {
    private fun work(name: String, group: Int? = null) = ComparedSet(name, setGroup = group)
    private fun warm(name: String) = ComparedSet(name, effort = Effort.WARMUP.value)

    private fun check(today: List<ComparedSet>, last: List<ComparedSet>, previous: List<String?>, pending: List<String>) {
        val result = matchSets(today, last)
        assertEquals(previous, result.previous.map { it?.name })
        assertEquals(pending, result.pending.map { it.name })
    }

    private val pairs = listOf(work("L1", 1), work("R1", 1), work("L2", 2), work("R2", 2))

    @Test
    fun `sets match by order and the rest stay pending`() =
        check(listOf(work("a")), listOf(work("1"), work("2"), work("3")), listOf("1"), listOf("2", "3"))

    @Test
    fun `without history nothing matches`() = check(listOf(work("a"), warm("w")), emptyList(), listOf(null, null), emptyList())

    @Test
    fun `extra sets today have no previous one`() =
        check(listOf(work("a"), work("b")), listOf(work("1")), listOf("1", null), emptyList())

    @Test
    fun `warmups match warmups`() = check(
        listOf(warm("w"), work("a")), listOf(warm("W1"), warm("W2"), work("1")), listOf("W1", "1"), emptyList(),
    )

    @Test
    fun `a skipped warmup is no longer pending`() =
        check(listOf(work("a")), listOf(warm("W"), work("1"), work("2")), listOf("1"), listOf("2"))

    @Test
    fun `an extra warmup does not shift work sets`() = check(
        listOf(warm("w1"), warm("w2"), work("a")), listOf(warm("W"), work("1"), work("2")), listOf("W", null, "1"), listOf("2"),
    )

    @Test
    fun `before the first set everything is pending in order`() =
        check(emptyList(), listOf(warm("W"), work("1"), work("2")), emptyList(), listOf("W", "1", "2"))

    @Test
    fun `groups match groups`() =
        check(listOf(work("l", 5), work("r", 5)), pairs, listOf("L1", "R1"), listOf("L2", "R2"))

    @Test
    fun `loose sets match group members before being grouped`() {
        check(listOf(work("l"), work("r")), pairs, listOf("L1", "R1"), listOf("L2", "R2"))
        check(listOf(work("l"), work("r"), work("l2")), pairs, listOf("L1", "R1", "L2"), listOf("R2"))
    }

    @Test
    fun `a bigger group today does not take from the next one`() = check(
        listOf(work("a", 1), work("b", 1), work("c", 1), work("d", 2)), pairs, listOf("L1", "R1", null, "L2"), listOf("R2"),
    )

    @Test
    fun `a smaller group today keeps the spare member pending until a loose set`() {
        val last = listOf(work("1", 1), work("2", 1), work("3", 1), work("4"))
        val group = listOf(work("a", 1), work("b", 1))
        check(group, last, listOf("1", "2"), listOf("3", "4"))
        check(group + work("c"), last, listOf("1", "2", "4"), emptyList())
    }

    @Test
    fun `a group after a loose set starts at the next group`() =
        check(listOf(work("a"), work("b", 1), work("c", 1)), pairs, listOf("L1", "L2", "R2"), emptyList())

    @Test
    fun `a group today takes one loose set per member`() = check(
        listOf(work("a", 1), work("b", 1)), listOf(work("1"), work("2"), work("3")), listOf("1", "2"), listOf("3"),
    )

    private fun continues(today: List<ComparedSet>, last: List<ComparedSet>): Boolean {
        val result = matchSets(today, last)
        return result.continuesGroup(result.pending.firstOrNull())
    }

    @Test
    fun `the other member of last time's group continues it`() {
        val result = matchSets(listOf(work("l")), pairs)
        assertTrue(result.continuesGroup(result.pending.first()))
        assertFalse(result.continuesGroup(result.pending.first { it.name == "L2" }))
    }

    @Test
    fun `the next group does not continue`() {
        val result = matchSets(listOf(work("l", 5), work("r", 5)), pairs)
        assertFalse(result.continuesGroup(result.pending.first { it.name == "L2" }))
    }

    @Test
    fun `nothing to continue`() {
        assertFalse(continues(emptyList(), pairs))
        assertFalse(matchSets(listOf(work("l")), pairs).continuesGroup(null))
        assertFalse(continues(listOf(work("a")), listOf(work("1"), work("2"))))
        // La última de hoy no tiene equivalente.
        assertFalse(continues(listOf(work("a"), work("b")), listOf(work("1", 1))))
    }

    @Test
    fun `a group of three continues after two`() =
        assertTrue(continues(listOf(work("a", 1), work("b", 1)), listOf(work("1", 1), work("2", 1), work("3", 1))))

    private fun checkBlocks(today: List<ComparedSet>, last: List<ComparedSet>, vararg expected: String, unilateral: Boolean = false) = assertEquals(
        expected.toList(),
        matchSets(today, last).blocks(today, unilateral).map { b ->
            "${b.number ?: "C"}:${b.done.joinToString(",") { it.name }}|${b.pending.joinToString(",") { it.name }}"
        },
    )

    @Test
    fun `pending pairs make one block each`() = checkBlocks(emptyList(), pairs, "1:|L1,R1", "2:|L2,R2")

    @Test
    fun `an ungrouped arm done shares the block with the other one`() =
        checkBlocks(listOf(work("l")), pairs, "1:l|R1", "2:|L2,R2")

    @Test
    fun `a grouped pair done leaves the other pending`() =
        checkBlocks(listOf(work("l", 5), work("r", 5)), pairs, "1:l,r|", "2:|L2,R2")

    @Test
    fun `a group of three with two done is one block`() = checkBlocks(
        listOf(work("a", 1), work("b", 1)), listOf(work("1", 1), work("2", 1), work("3", 1)), "1:a,b|3",
    )

    @Test
    fun `a warmup has no number and uses none`() {
        checkBlocks(listOf(warm("w")), listOf(warm("W"), work("1"), work("2")), "C:w|", "1:|1", "2:|2")
        checkBlocks(emptyList(), listOf(warm("W"), work("1")), "C:|W", "1:|1")
    }

    @Test
    fun `loose sets without history`() = checkBlocks(listOf(work("a"), work("b")), emptyList(), "1:a|", "2:b|")

    @Test
    fun `more sets today than last time`() =
        checkBlocks(listOf(work("a"), work("b")), listOf(work("1")), "1:a|", "2:b|")

    @Test
    fun `a unilateral exercise pairs loose sets like saving does`() {
        val loose = listOf(work("1"), work("2"), work("3"), work("4"))
        checkBlocks(emptyList(), loose, "1:|1,2", "2:|3,4", unilateral = true)
        checkBlocks(listOf(work("a")), loose, "1:a|2", "2:|3,4", unilateral = true)
        checkBlocks(listOf(work("a", 1), work("b", 1)), loose, "1:a,b|", "2:|3,4", unilateral = true)
        checkBlocks(listOf(work("a")), listOf(warm("W"), work("1"), work("2")), "1:a|2", unilateral = true)
        checkBlocks(emptyList(), listOf(warm("W"), work("1"), work("2")), "C:|W", "1:|1,2", unilateral = true)
    }

    @Test
    fun `an open side takes only the first of a pending pair`() =
        checkBlocks(listOf(work("a"), work("b"), work("c")), listOf(work("1"), work("2"), work("3", 1), work("4", 1)), "1:a|", "2:b|", "3:c|4", unilateral = true)

    private fun otherSide(today: List<ComparedSet>, last: List<ComparedSet> = emptyList(), unilateral: Boolean = true) =
        matchSets(today, last).otherSideNext(today, unilateral)

    @Test
    fun `without marking or reference there is never another side`() {
        assertFalse(otherSide(emptyList(), unilateral = false))
        assertFalse(otherSide(listOf(work("l")), unilateral = false))
        assertFalse(otherSide(listOf(work("l", 1)), unilateral = false))
    }

    @Test
    fun `a grouped reference works the same without marking`() {
        assertTrue(otherSide(listOf(work("l")), pairs, unilateral = false))
        assertFalse(otherSide(listOf(work("l", 5), work("r", 5)), pairs, unilateral = false))
        assertFalse(otherSide(listOf(warm("w")), pairs, unilateral = false))
    }

    @Test
    fun `a marked exercise is open after one side`() {
        assertFalse(otherSide(emptyList()))
        assertTrue(otherSide(listOf(work("l"))))
        assertTrue(otherSide(listOf(work("l", 1))))
        assertFalse(otherSide(listOf(work("l", 1), work("r", 1))))
        assertTrue(otherSide(listOf(warm("w"))))
    }

    @Test
    fun `a warmup and a work set are not two sides`() = assertTrue(otherSide(listOf(warm("w"), work("l"))))

    @Test
    fun `two loose sets already done are a pair`() {
        assertFalse(otherSide(listOf(work("a"), work("b"))))
        assertTrue(otherSide(listOf(work("a"), work("b"), work("c"))))
    }

    @Test
    fun `diffs keep sign and order`() = assertEquals(
        listOf(SetDiff(Metric.WEIGHT, 2.5, true), SetDiff(Metric.REPS, -1.0, false)),
        diffs(ComparedSet(weightKg = 62.5, reps = 9.0), ComparedSet(weightKg = 60.0, reps = 10.0)),
    )

    @Test
    fun `equal values give zero and missing ones are skipped`() = assertEquals(
        listOf(SetDiff(Metric.WEIGHT, 0.0, null)),
        diffs(ComparedSet(weightKg = 60.001, reps = 10.0), ComparedSet(weightKg = 60.0, timeSec = 30)),
    )

    @Test
    fun `more time is better only without distance`() {
        assertEquals(listOf(SetDiff(Metric.TIME, 15.0, true)), diffs(ComparedSet(timeSec = 45), ComparedSet(timeSec = 30)))
        assertEquals(
            listOf(SetDiff(Metric.TIME, 15.0, null), SetDiff(Metric.DISTANCE, -100.0, false)),
            diffs(ComparedSet(timeSec = 315, distanceM = 900.0), ComparedSet(timeSec = 300, distanceM = 1000.0)),
        )
    }

    @Test
    fun `totals skip warmups and count a group once`() = assertEquals(
        SetTotals(volumeKg = 700.0, series = 2, reps = 15.0, timeSec = 30, distanceM = 100.0),
        setTotals(
            listOf(
                ComparedSet(weightKg = 100.0, reps = 10.0, timeSec = 60, effort = Effort.WARMUP.value),
                ComparedSet(weightKg = 50.0, reps = 5.0, setGroup = 1),
                ComparedSet(weightKg = 50.0, reps = 5.0, setGroup = 1),
                ComparedSet(weightKg = 40.0, reps = 5.0, timeSec = 30, distanceM = 100.0),
            )
        ),
    )

    @Test
    fun `mean gap runs from the end of a series to the start of the next`() {
        assertEquals(90L, meanGapSec(listOf(0L..20_000L, 80_000L..100_000L, 220_000L..220_000L)))
        assertEquals(60L, meanGapSec(listOf(0L..0L, 1_000L..1_000L, 61_000L..61_000L)))
        assertNull(meanGapSec(listOf(0L..20_000L)))
        assertNull(meanGapSec(listOf(0L..0L, 9_999L..9_999L)))
    }

    @Test
    fun `diffs are written with sign and unit`() {
        fun text(metric: Metric, amount: Double, unit: WeightUnit = WeightUnit.KG) = Fmt.diff(SetDiff(metric, amount, null), unit)
        assertEquals("+2,5 kg", text(Metric.WEIGHT, 2.5))
        assertEquals("+5,51 lb", text(Metric.WEIGHT, 2.5, WeightUnit.LB))
        assertEquals("−1 rep", text(Metric.REPS, -1.0))
        assertEquals("+2 reps", text(Metric.REPS, 2.0))
        assertEquals("+0,5 reps", text(Metric.REPS, 0.5))
        assertEquals("+15 s", text(Metric.TIME, 15.0))
        assertEquals("+1:30", text(Metric.TIME, 90.0))
        assertEquals("−100 m", text(Metric.DISTANCE, -100.0))
    }
}
