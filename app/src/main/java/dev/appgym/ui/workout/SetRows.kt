package dev.appgym.ui.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.appgym.data.db.WorkoutSet
import dev.appgym.domain.Calc
import dev.appgym.domain.Effort
import dev.appgym.domain.Fmt
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.bySeries
import dev.appgym.domain.diffs
import dev.appgym.domain.isWork
import dev.appgym.domain.meanGapSec
import dev.appgym.domain.seriesCount
import dev.appgym.domain.setTotals
import dev.appgym.ui.components.ContextMenu
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.menuClickable
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.theme.gym
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun SetRowBase(
    background: Color, onClickLabel: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, minHeight: Int = 54, menu: (() -> List<MenuItem>)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    ContextMenu(menu) { onLongClick ->
        Row(
            modifier
                .fillMaxWidth()
                .background(background)
                .menuClickable(onLongClick, onClickLabel = onClickLabel, onClick = onClick)
                .heightIn(min = minHeight.dp)
                .padding(start = 12.dp, end = Gutter, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Una serie con su número; si es un grupo, uno solo para todas sus filas. [strong]: hecha o la que toca. */
@Composable
internal fun SeriesBlockView(number: Int?, size: Int, strong: Boolean, rows: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    val label = (number?.let { "Serie $it" } ?: "Calentamiento") + if (size > 1) ", $size juntas" else ""
    Row(
        Modifier
            .fillMaxWidth()
            .ruleBottom(line)
            .drawBehind {
                val thick = 1.dp.toPx()
                drawRect(line, Offset(48.dp.toPx() - thick, 0f), Size(thick, this.size.height))
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(48.dp).clearAndSetSemantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            val style = MaterialTheme.typography.headlineLarge
            Text(
                number?.toString() ?: "C",
                Modifier.padding(horizontal = 4.dp),
                style = style,
                color = if (strong) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = style.fontSize),
            )
        }
        Column(Modifier.weight(1f), content = rows)
    }
}

/** Serie hecha, comparada con [last] si la hay. */
@Composable
internal fun SetRowView(
    set: WorkoutSet, last: WorkoutSet?, unit: WeightUnit, record: Boolean, selected: Boolean, flash: Boolean = false,
    menu: (() -> List<MenuItem>)? = null, onClick: () -> Unit,
) {
    // Recién guardada: el acento barre la fila de lado a lado.
    val sweep = remember { Animatable(if (flash) 0f else 1f) }
    LaunchedEffect(flash) { if (flash) sweep.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    val accent = MaterialTheme.gym.obi
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    val effort = Effort.of(set.effort)
    SetRowBase(
        if (selected) colors.secondaryContainer else Color.Transparent,
        "Editar serie",
        onClick,
        Modifier.drawWithContent {
            drawContent()
            val t = sweep.value
            if (t < 1f) {
                val from = size.width * ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)
                drawRect(accent, Offset(from, 0f), Size(size.width * (t / 0.4f).coerceAtMost(1f) - from, size.height))
            }
        },
        menu = menu,
    ) {
        if (effort != null) Box(Modifier.size(12.dp).background(MaterialTheme.gym.effort(effort)))
        Column(Modifier.weight(1f)) {
            Text(Fmt.set(set, unit), style = MaterialTheme.typography.headlineSmall)
            if (last != null) Text(
                "Antes ${Fmt.set(last, unit)}",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (set.note.isNotBlank()) Text(
                set.note,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (record) Tag("Récord", MaterialTheme.gym.record)
            else if (last != null) {
                val all = diffs(set, last)
                val changed = all.filter { it.amount != 0.0 }
                if (all.isNotEmpty() && changed.isEmpty()) {
                    Text("Igual", style = MaterialTheme.typography.titleSmall, color = muted)
                } else if (changed.isNotEmpty()) {
                    val primary = changed.first()
                    val color = when (primary.better) {
                        true -> colors.tertiary
                        false -> colors.error
                        null -> colors.onSurface
                    }
                    Text(
                        changed.joinToString(" ") { Fmt.diff(it, unit) },
                        style = MaterialTheme.typography.titleSmall,
                        color = color,
                    )
                }
            }
            val max = if (set.isWork) set.weightKg?.let { w -> set.reps?.let { Calc.oneRepMax(w, it) } } else null
            val sub = when {
                max != null -> "1RM ${Fmt.oneRepMax(max, unit)}"
                effort != null -> effort.label
                else -> null
            }
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}

/** Serie de la sesión de referencia que aún no se ha hecho hoy. [current] es la que toca ahora. */
@Composable
internal fun GhostRowView(
    set: WorkoutSet, unit: WeightUnit, current: Boolean, modifier: Modifier = Modifier,
    restLabel: String? = null, suggestion: String? = null, reason: String? = null, applied: Boolean = false, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    SetRowBase(
        if (current) colors.surfaceContainerLow else Color.Transparent,
        if (suggestion != null && !applied) "Usar la sugerencia" else "Copiar al editor",
        onClick,
        modifier.semantics { stateDescription = "De la sesión de referencia" + if (applied) ", sugerencia aplicada" else "" },
        minHeight = if (current) 54 else 44,
    ) {
        Column(Modifier.weight(1f)) {
            val head = "Antes ${Fmt.set(set, unit)}" + if (suggestion != null) " · $suggestion" else ""
            Text(
                head,
                style = if (current) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                color = if (current) colors.onSurface else muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (current && reason != null) Text(
                reason,
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (current && restLabel != null) {
            Text(restLabel, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
        }
    }
}

private class SummaryRow(val label: String, val today: String, val last: String?, val delta: String?)

private fun deltaText(now: Double, old: Double, format: (Double) -> String): String {
    val d = now - old
    if (abs(d) < 0.05) return "="
    return (if (d > 0) "+" else "−") + format(abs(d))
}

/** Totales de hoy y de la sesión de referencia, con diferencia a la derecha. */
@Composable
internal fun SetsSummary(today: List<WorkoutSet>, last: List<WorkoutSet>, lastLabel: String, unit: WeightUnit) {
    val tNow = setTotals(today)
    val tOld = setTotals(last)
    val compare = last.isNotEmpty()
    val gapNow = meanGapSec(today.filter { it.isWork }.bySeries().map { s -> s.minOf { it.completedAt }..s.maxOf { it.completedAt } })
    val gapOld = meanGapSec(last.filter { it.isWork }.bySeries().map { s -> s.minOf { it.completedAt }..s.maxOf { it.completedAt } })
    val bestNow = today.filter { it.isWork }.mapNotNull { s -> s.weightKg?.let { w -> s.reps?.let { Calc.oneRepMax(w, it) } } }.maxOrNull()
    val bestOld = last.filter { it.isWork }.mapNotNull { s -> s.weightKg?.let { w -> s.reps?.let { Calc.oneRepMax(w, it) } } }.maxOrNull()

    val rows = buildList {
        if (tNow.volumeKg > 0 || tOld.volumeKg > 0) add(
            SummaryRow(
                "Volumen",
                if (tNow.volumeKg > 0) Fmt.volume(tNow.volumeKg, unit) else "—",
                if (tOld.volumeKg > 0) Fmt.volume(tOld.volumeKg, unit) else "—",
                if (compare && tNow.volumeKg > 0 && tOld.volumeKg > 0) deltaText(tNow.volumeKg * unit.perKg, tOld.volumeKg * unit.perKg) { Fmt.big(it) } else null,
            )
        )
        if (tNow.reps > 0 || tOld.reps > 0) add(
            SummaryRow(
                "Repeticiones",
                if (tNow.reps > 0) Fmt.num(tNow.reps) else "—",
                if (tOld.reps > 0) Fmt.num(tOld.reps) else "—",
                if (compare && tNow.reps > 0 && tOld.reps > 0) deltaText(tNow.reps, tOld.reps) { Fmt.num(it) } else null,
            )
        )
        if (bestNow != null || bestOld != null) add(
            SummaryRow(
                "Mejor 1RM",
                bestNow?.let { Fmt.oneRepMax(it, unit) } ?: "—",
                bestOld?.let { Fmt.oneRepMax(it, unit) } ?: "—",
                if (compare && bestNow != null && bestOld != null) deltaText(bestNow * unit.perKg, bestOld * unit.perKg) { Fmt.num(it, 1) } else null,
            )
        )
        if (tNow.timeSec > 0 || tOld.timeSec > 0) add(
            SummaryRow(
                "Tiempo",
                if (tNow.timeSec > 0) Fmt.clock(tNow.timeSec.toLong()) else "—",
                if (tOld.timeSec > 0) Fmt.clock(tOld.timeSec.toLong()) else "—",
                null,
            )
        )
        if (tNow.distanceM > 0 || tOld.distanceM > 0) add(
            SummaryRow(
                "Distancia",
                if (tNow.distanceM > 0) Fmt.distance(tNow.distanceM) else "—",
                if (tOld.distanceM > 0) Fmt.distance(tOld.distanceM) else "—",
                null,
            )
        )
        if (gapNow != null || gapOld != null) add(
            SummaryRow(
                "Media entre series",
                gapNow?.let { Fmt.clock(it) } ?: "—",
                gapOld?.let { Fmt.clock(it) } ?: "—",
                null,
            )
        )
    }
    if (rows.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    val done = today.seriesCount()
    val countLabel = if (done == 1) "1 serie" else "$done series"

    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(countLabel, Modifier.weight(1.3f), style = MaterialTheme.typography.titleSmall)
            Text("Hoy", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (compare) {
                Text(lastLabel, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("", Modifier.weight(0.8f))
            }
        }
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().ruleTop(colors.outlineVariant).padding(horizontal = Gutter, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(row.label, Modifier.weight(1.3f), style = MaterialTheme.typography.bodyMedium, color = muted)
                Text(row.today, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                if (compare) {
                    Text(row.last ?: "—", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = muted)
                    Text(
                        row.delta.orEmpty(),
                        Modifier.weight(0.8f),
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
        Rule()
    }
}

/** Lo que daría la serie que hay en el editor, en franja de tres celdas. [best] es el mejor 1RM anterior, en kg. */
@Composable
internal fun LiveStats(weightKg: Double?, reps: Double?, best: Double?, unit: WeightUnit) {
    val max = if (weightKg != null && reps != null) Calc.oneRepMax(weightKg, reps) else null
    val volume = Calc.volume(weightKg, reps)
    val pct = if (best != null && best > 0 && weightKg != null && weightKg > 0) "${(weightKg / best * 100).roundToInt()} %" else "—"
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = Gutter, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiveCell(max?.let { Fmt.oneRepMax(it, unit) } ?: "—", "1RM estimado", Modifier.weight(1f))
        LiveCell(if (volume > 0) Fmt.volume(volume, unit) else "—", "volumen", Modifier.weight(1f))
        LiveCell(pct, "de tu 1RM", Modifier.weight(1f))
    }
}

@Composable
private fun LiveCell(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
