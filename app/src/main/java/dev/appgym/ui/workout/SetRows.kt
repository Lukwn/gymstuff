package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Calc
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.bySeries
import dev.appgym.domain.diffs
import dev.appgym.domain.isWork
import dev.appgym.domain.meanGapSec
import dev.appgym.domain.setTotals
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Tag
import dev.appgym.ui.theme.gym
import kotlin.math.roundToInt

/** Barra lateral de un grupo. [Start] deja un hueco arriba para separarlo del grupo anterior. */
internal enum class GroupBar { Start, Rest }

internal fun groupBars(sets: List<WorkoutSet>): Map<Long, GroupBar> = sets.bySeries().filter { it.size > 1 }
    .flatMap { group -> group.mapIndexed { i, s -> s.id to if (i == 0) GroupBar.Start else GroupBar.Rest } }.toMap()

@Composable
private fun SetRowBase(
    number: Int?, groupBar: GroupBar?, selected: Boolean, onClickLabel: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, contentAlpha: Float = 1f, content: @Composable RowScope.() -> Unit,
) {
    val bar = MaterialTheme.colorScheme.tertiary
    Row(
        modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .drawBehind {
                if (groupBar != null) {
                    val top = if (groupBar == GroupBar.Start) 4.dp.toPx() else 0f
                    drawRect(bar, Offset(0f, top), Size(4.dp.toPx(), size.height - top))
                }
            }
            .clickable(onClickLabel = onClickLabel, onClick = onClick)
            .alpha(contentAlpha)
            .heightIn(min = 52.dp).padding(horizontal = Gutter, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(number?.toString() ?: "C", Modifier.width(20.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun EffortMark(effort: Int?) {
    val e = Effort.of(effort) ?: return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(e.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.size(10.dp).background(MaterialTheme.gym.effort(e), CircleShape))
    }
}

/** Serie hecha, comparada con [last] si la hay. */
@Composable
internal fun SetRowView(
    number: Int?, set: WorkoutSet, last: WorkoutSet?, unit: WeightUnit,
    groupBar: GroupBar?, record: Boolean, selected: Boolean, onClick: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    SetRowBase(number, groupBar, selected, "Editar serie", onClick) {
        Column(Modifier.weight(1f)) {
            Text(Fmt.set(set, unit), style = MaterialTheme.typography.headlineSmall)
            if (last != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Antes ${Fmt.set(last, unit)}", style = MaterialTheme.typography.bodySmall, color = muted)
                val all = diffs(set, last)
                if (all.isNotEmpty() && all.all { it.amount == 0.0 }) {
                    Text("Igual", style = MaterialTheme.typography.labelMedium, color = muted)
                } else all.filter { it.amount != 0.0 }.forEach {
                    val color = when (it.better) {
                        true -> MaterialTheme.colorScheme.tertiary
                        false -> MaterialTheme.colorScheme.error
                        null -> muted
                    }
                    Text(Fmt.diff(it, unit), style = MaterialTheme.typography.labelMedium, color = color)
                }
            }
            if (set.note.isNotBlank()) Text(set.note, style = MaterialTheme.typography.bodySmall, color = muted)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (record || set.effort != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (record) Tag("Récord", MaterialTheme.gym.record)
                EffortMark(set.effort)
            }
            val max = if (set.isWork) set.weightKg?.let { w -> set.reps?.let { Calc.oneRepMax(w, it) } } else null
            if (max != null) Text("1RM ${Fmt.oneRepMax(max, unit)}", style = MaterialTheme.typography.labelMedium, color = muted)
        }
    }
}

/** Serie de la sesión de referencia que aún no se ha hecho hoy. Con [suggestion], la que toca. */
@Composable
internal fun GhostRowView(
    number: Int?, set: WorkoutSet, unit: WeightUnit, groupBar: GroupBar?, selected: Boolean,
    suggestion: String? = null, reason: String? = null, applied: Boolean = false, onClick: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    SetRowBase(
        number, groupBar, selected, if (suggestion != null && !applied) "Usar la sugerencia" else "Copiar al editor", onClick,
        Modifier.semantics { stateDescription = "De la sesión de referencia" + if (applied) ", sugerencia aplicada" else "" },
        contentAlpha = if (selected || suggestion != null) 1f else 0.7f,
    ) {
        Column(Modifier.weight(1f)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(Fmt.set(set, unit), style = MaterialTheme.typography.headlineSmall, color = muted)
                if (suggestion != null) Text(
                    "→ $suggestion", style = MaterialTheme.typography.headlineSmall,
                    color = if (applied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (reason != null) Text(reason, style = MaterialTheme.typography.bodySmall, color = muted)
        }
        EffortMark(set.effort)
    }
}

private class SummaryRow(val label: String, val today: String?, val last: String?)

private fun summaryValues(sets: List<WorkoutSet>, unit: WeightUnit): List<String?> {
    val t = setTotals(sets)
    val gap = meanGapSec(sets.filter { it.isWork }.bySeries().map { s -> s.minOf { it.completedAt }..s.maxOf { it.completedAt } })
    return listOf(
        t.volumeKg.takeIf { it > 0 }?.let { Fmt.volume(it, unit) },
        t.series.takeIf { it > 0 }?.toString(),
        t.reps.takeIf { it > 0 }?.let { Fmt.num(it) },
        t.timeSec.takeIf { it > 0 }?.let { Fmt.clock(it.toLong()) },
        t.distanceM.takeIf { it > 0 }?.let { Fmt.distance(it) },
        gap?.takeIf { it > 0 }?.let { Fmt.clock(it) },
    )
}

/** Totales de hoy y de la sesión de referencia, que es la del día [lastLabel]. */
@Composable
internal fun SetsSummary(today: List<WorkoutSet>, last: List<WorkoutSet>, lastLabel: String, unit: WeightUnit) {
    val labels = listOf("Volumen", "Series", "Repeticiones", "Tiempo", "Distancia", "Media entre series")
    val now = summaryValues(today, unit)
    val old = summaryValues(last, unit)
    val rows = labels.indices.filter { now[it] != null || old[it] != null }.map { SummaryRow(labels[it], now[it], old[it]) }
    if (rows.isEmpty()) return
    val compare = last.isNotEmpty()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val style = MaterialTheme.typography.labelMedium
                Spacer(Modifier.weight(1.4f))
                Text("Hoy", Modifier.weight(1f), style = style, color = muted, textAlign = TextAlign.End)
                if (compare) Text(lastLabel, Modifier.weight(1f), style = style, color = muted, textAlign = TextAlign.End)
            }
            rows.forEach { row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(row.label, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium)
                    Text(row.today ?: "—", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                    if (compare) Text(row.last ?: "—", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = muted, textAlign = TextAlign.End)
                }
            }
        }
    }
}

/** Lo que daría la serie que hay en el editor. [best] es el mejor 1RM anterior, en kg. */
@Composable
internal fun LiveStats(weightKg: Double?, reps: Double?, best: Double?, unit: WeightUnit) {
    val max = if (weightKg != null && reps != null) Calc.oneRepMax(weightKg, reps) else null
    val volume = Calc.volume(weightKg, reps)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
        LiveStat("1RM", max?.let { Fmt.oneRepMax(it, unit) } ?: "—")
        LiveStat("Volumen", if (volume > 0) Fmt.volume(volume, unit) else "—")
        if (best != null && best > 0 && weightKg != null && weightKg > 0) {
            LiveStat("Peso", "${(weightKg / best * 100).roundToInt()} %", "de tu 1RM")
        }
    }
}

@Composable
private fun LiveStat(label: String, value: String, after: String? = null) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = muted)
        Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleSmall)
        if (after != null) Text(after, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = muted)
    }
}
