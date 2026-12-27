package dev.appgym.ui.week

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.appgym.domain.ADVICE_HEADER
import dev.appgym.domain.AVERAGE_CAPTION
import dev.appgym.domain.DaySteps
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import dev.appgym.domain.SETS_NOW
import dev.appgym.domain.SETS_USUAL
import dev.appgym.domain.TrainedWeek
import dev.appgym.domain.UserGoal
import dev.appgym.domain.VarietyKind
import dev.appgym.domain.WeekSteps
import dev.appgym.domain.WeekSummary
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.adviceText
import dev.appgym.domain.bigWeight
import dev.appgym.domain.coverReason
import dev.appgym.domain.coverTitle
import dev.appgym.domain.leadText
import dev.appgym.domain.leadTitle
import dev.appgym.domain.liftAverage
import dev.appgym.domain.liftValue
import dev.appgym.domain.markBefore
import dev.appgym.domain.markValue
import dev.appgym.domain.metricValue
import dev.appgym.domain.moreMarks
import dev.appgym.domain.oneRepMaxHint
import dev.appgym.domain.secondText
import dev.appgym.domain.secondTitle
import dev.appgym.domain.stepsText
import dev.appgym.domain.stepsTitle
import dev.appgym.domain.varietyValue
import dev.appgym.domain.weekAverageText
import dev.appgym.domain.weekBarsCaption
import dev.appgym.domain.weekNote
import dev.appgym.domain.weekRows
import dev.appgym.domain.weekTitle
import dev.appgym.ui.components.FrontMuscles
import dev.appgym.ui.components.Illustration
import dev.appgym.ui.components.MuscleCrop
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.photo
import dev.appgym.ui.health.compact
import dev.appgym.ui.theme.BlockShape
import dev.appgym.ui.theme.PolygonShape
import dev.appgym.ui.theme.SlantParallelogramShape
import dev.appgym.ui.theme.gym
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlin.math.ceil

internal fun obiLead(goal: UserGoal?) = goal == UserGoal.STRENGTH || goal == null || goal == UserGoal.HEALTH

internal fun obiSecond(goal: UserGoal?) = goal == UserGoal.WEIGHT_LOSS

private val dayDate = DateTimeFormatter.ofPattern("d/M", Fmt.locale)
private val monthDate = DateTimeFormatter.ofPattern("d MMM", Fmt.locale)

private fun letter(date: LocalDate) = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Fmt.locale)

/** Ocupa el alto útil a partir de [top], con los márgenes de la maqueta. */
@Composable
private fun Area(
    frame: Frame, top: Dp, bottom: Dp = 0.dp, height: Dp? = null, start: Dp = 16.dp, end: Dp = 16.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        Modifier.offset(y = frame.top + top).fillMaxWidth()
            .height(height ?: (frame.height - top - bottom)).padding(start = start, end = end),
        content = content,
    )
}

// --- Portada ---

@Composable
internal fun CoverStory(frame: Frame, s: WeekSummary) {
    val gym = MaterialTheme.gym
    Slab(0.dp, frame.top + 478.dp + frame.extra, gym.obi, BlockShape(bottomEnd = 72.dp)) {
        Box(Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, top = frame.top + 90.dp, bottom = 86.dp), Alignment.BottomStart) {
            FitText(coverTitle(s.kind), d1(), color = gym.onObi, maxLines = 2)
        }
    }
    val low = frame.top + 411.dp + frame.extra
    Slab(low, frame.full - low, MaterialTheme.colorScheme.surfaceContainerLow, BlockShape(topStart = 72.dp))
    Area(frame, 503.dp + frame.extra, bottom = 30.dp) {
        FitText(coverReason(s), lead(), Modifier.weight(1f, fill = false).heightIn(min = 76.dp))
        Spacer(Modifier.height(22.dp))
        WeekDays(s.grid.last())
    }
}

/** Los siete días de la semana, con los entrenados en obi. */
@Composable
private fun WeekDays(week: TrainedWeek) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val trained = week.days.size
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$trained días entrenados" }) {
        repeat(7) { i ->
            val date = week.start.plusDays(i.toLong())
            val done = date in week.days
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(letter(date), color = colors.onSurfaceVariant, style = small())
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.fillMaxWidth().height(44.dp).clip(SlantParallelogramShape(0.18f))
                        .background(if (done) gym.obi else colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Display("${date.dayOfMonth}", d5(), color = if (done) gym.onObi else colors.onSurfaceVariant)
                }
            }
        }
    }
}

// --- Tu semana ---

@Composable
internal fun FiguresStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    Slab(0.dp, frame.full, colors.surfaceContainerLow, BlockShape(bottomStart = 214.dp + frame.bottom, bottomEnd = 284.dp + frame.bottom))
    Area(frame, 82.dp, bottom = 22.dp, start = 14.dp, end = 14.dp) {
        FitText(weekTitle(s), d3(), Modifier.padding(horizontal = 2.dp).height(96.dp), maxLines = 2)
        Bars(s, Modifier.weight(1f))
        val (before, now) = weekBarsCaption(s)
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 7.dp, end = 2.dp), Arrangement.SpaceBetween) {
            Text(before.orEmpty(), color = muted, style = small())
            Text(now, style = small().copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
        }
        Spacer(Modifier.height(36.dp))
        Column(Modifier.padding(horizontal = 2.dp)) {
            weekAverageText(s)?.let {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceBetween) {
                    Text(it, color = muted, style = small())
                    Text(AVERAGE_CAPTION, color = muted, style = small())
                }
            }
            weekRows(s, unit).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(row.label, Modifier.weight(1f).alignByBaseline(), style = body())
                    Display(row.value, d4(), Modifier.alignByBaseline())
                    row.average?.let {
                        Display(it, d5(), Modifier.widthIn(min = 86.dp).alignByBaseline(), color = muted, align = TextAlign.End)
                    }
                }
            }
            Text(weekNote(s).orEmpty(), Modifier.padding(top = 6.dp), color = muted, style = small(), minLines = 1)
        }
    }
}

/** Una barra por semana: las de antes y, más ancha y en obi, esta. */
@Composable
private fun Bars(s: WeekSummary, modifier: Modifier) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val weeks = s.previous + s.current
    val max = weeks.maxOf { s.metric.of(it) }
    val description = weeks.joinToString(prefix = "${s.metric.unit} por semana: ") { metricValue(s.metric, it) }
    val slant = PolygonShape { size ->
        val dx = 16.dp.toPx()
        listOf(Offset(dx, 0f), Offset(size.width, 0f), Offset(size.width - dx, size.height), Offset(0f, size.height))
    }
    BoxWithConstraints(modifier.fillMaxWidth().padding(top = 12.dp).clearAndSetSemantics { contentDescription = description }) {
        val tallest = maxHeight - 72.dp
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy((-7).dp), verticalAlignment = Alignment.Bottom) {
            if (weeks.size == 1) Spacer(Modifier.weight(4f))
            weeks.forEachIndexed { i, figures ->
                val last = i == weeks.lastIndex
                val height = if (max > 0) tallest * (s.metric.of(figures) / max).toFloat() else 0.dp
                Column(Modifier.weight(if (last) 1.75f else 1f)) {
                    FitText(
                        metricValue(s.metric, figures),
                        if (last) d2() else d5(),
                        Modifier.padding(start = 8.dp, bottom = if (last) 6.dp else 5.dp),
                        color = if (last) colors.onBackground else colors.onSurfaceVariant,
                        maxLines = 1,
                        align = TextAlign.Center,
                    )
                    Box(
                        Modifier.fillMaxWidth().height(height).clip(slant)
                            .background(if (last) gym.obi else colors.surfaceContainerHigh)
                    )
                }
            }
        }
    }
}

// --- Primera historia del objetivo ---

@Composable
internal fun LeadStory(frame: Frame, s: WeekSummary, data: WeekData) {
    when (s.goal) {
        UserGoal.STRENGTH -> LiftsStory(frame, s, data)
        UserGoal.HYPERTROPHY -> MusclesStory(frame, s)
        UserGoal.WEIGHT_LOSS -> WeightStory(frame, s, data.unit)
        UserGoal.HEALTH, null -> RegularityStory(frame, s)
    }
}

@Composable
private fun LiftsStory(frame: Frame, s: WeekSummary, data: WeekData) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val lift = s.lifts.firstOrNull() ?: return
    val art = illustrations()
    val exercise = data.featured
    val drawing = exercise?.takeIf { art.photo(it, null) == null }?.let { art.resolve(it.id, it.catalogKey, null) }
    Slab(0.dp, frame.top + 470.dp + frame.extra, gym.obi, BlockShape(bottomEnd = 60.dp)) {
        if (drawing != null) {
            Illustration(
                drawing, onObi = true,
                Modifier.offset(x = 62.dp + (frame.width - 344.dp), y = frame.top + 196.dp + frame.extra)
                    .wrapContentSize(Alignment.TopStart, unbounded = true).size(330.dp),
                small = false,
            )
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = frame.top + 80.dp)) {
            FitText(leadTitle(s), d3(), Modifier.height(42.dp), color = gym.onObi, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Display(bigWeight(lift.oneRepMaxKg, data.unit), condensed(148, 132), Modifier.alignByBaseline(), color = gym.onObi)
                Display(data.unit.label, condensed(52, 52), Modifier.alignByBaseline(), color = gym.onObi)
            }
        }
    }
    val low = frame.top + 415.dp + frame.extra
    Slab(low, frame.full - low, colors.surfaceContainerLow, BlockShape(topStart = 60.dp))
    Area(frame, 483.dp + frame.extra, bottom = 10.dp) {
        FitText(leadText(s, data.unit), lead(), Modifier.weight(1f, fill = false))
        Spacer(Modifier.height(14.dp))
        s.lifts.drop(1).take(3).forEach { other ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(other.name, Modifier.weight(1f).alignByBaseline(), style = body(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Display(liftValue(other.oneRepMaxKg, data.unit), d4(), Modifier.alignByBaseline())
                Display(
                    liftValue(other.averageKg, data.unit), d5(), Modifier.widthIn(min = 70.dp).alignByBaseline(),
                    color = colors.onSurfaceVariant, align = TextAlign.End,
                )
            }
        }
        oneRepMaxHint(s.level)?.let { Text(it, Modifier.padding(top = 6.dp), color = colors.onSurfaceVariant, style = small()) }
    }
}

@Composable
private fun MusclesStory(frame: Frame, s: WeekSummary) {
    val colors = MaterialTheme.colorScheme
    val steps = MaterialTheme.gym.load
    val worked = s.muscles.filter { it.sets > 0 }
    val max = worked.maxOfOrNull { it.sets } ?: 1.0
    FrontMuscles(
        worked.associate { it.muscle to steps[(ceil(it.sets / max * steps.size).toInt() - 1).coerceIn(steps.indices)] },
        "Músculos trabajados: " + worked.joinToString { it.muscle.label },
        Modifier.offset(x = 84.dp + (frame.width - 344.dp), y = frame.top + 150.dp)
            .wrapContentSize(Alignment.TopStart, unbounded = true).size(390.dp, 780.dp),
    )
    Slab(0.dp, frame.top + 196.dp, colors.surfaceContainerLow, BlockShape(bottomEnd = 36.dp)) {
        FitText(
            leadTitle(s), d3(),
            Modifier.padding(start = 16.dp, end = 16.dp, top = frame.top + 78.dp).height(90.dp), maxLines = 2,
        )
    }
    Column(Modifier.offset(y = frame.top + 196.dp).width(128.dp).height(frame.height - 196.dp).padding(start = 16.dp)) {
        worked.take(5).forEach { m ->
            Column(Modifier.padding(bottom = 15.dp).semantics(mergeDescendants = true) {}) {
                Text(m.muscle.label, style = small(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Display(Fmt.num(m.sets, 1), d3(), Modifier.alignByBaseline())
                    m.average?.let {
                        Display(Fmt.num(it, 0), d5(), Modifier.alignByBaseline(), color = colors.onSurfaceVariant)
                    }
                }
            }
        }
        Text(leadText(s, WeightUnit.KG), color = colors.onSurfaceVariant, style = small())
    }
}

@Composable
private fun WeightStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    val colors = MaterialTheme.colorScheme
    val trend = s.weight ?: return
    Slab(0.dp, frame.top + 320.dp, colors.surfaceContainerLow, BlockShape(bottomEnd = 36.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = frame.top + 80.dp)) {
            FitText(leadTitle(s), d3(), Modifier.height(100.dp), maxLines = 2)
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Display(bigWeight(trend.currentKg, unit), d1(), Modifier.alignByBaseline())
                Display(unit.label, d3(), Modifier.alignByBaseline())
            }
        }
    }
    val chart = 210.dp + frame.extra / 2
    Area(frame, 312.dp, bottom = 0.dp, start = 0.dp, end = 0.dp) {
        WeightChart(s, unit, Modifier.fillMaxWidth().height(chart))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.SpaceBetween) {
            Text(monthDate.format(trend.weeks.first().start), color = colors.onSurfaceVariant, style = small())
            Text(monthDate.format(s.start.plusDays(6)), color = colors.onSurfaceVariant, style = small())
        }
        Spacer(Modifier.height(16.dp))
        FitText(leadText(s, unit), lead(), Modifier.weight(1f).padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
    }
}

/** Media de cada semana en línea y cuadrados; las pesadas sueltas, en puntos. */
@Composable
private fun WeightChart(s: WeekSummary, unit: WeightUnit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val trend = s.weight ?: return
    val values = trend.points.map { it.kg }
    val high = values.max()
    val span = (high - values.min()).coerceAtLeast(1.0)
    val first = trend.weeks.first().start
    val description = trend.weeks.filter { it.kg != null }
        .joinToString(prefix = "Peso medio por semana: ") { "${bigWeight(it.kg!!, unit)} ${unit.label}" }
    Canvas(modifier.semantics { contentDescription = description }) {
        val pad = 30.dp.toPx()
        val margin = 20.dp.toPx()
        val step = (size.width - 2 * pad) / (trend.weeks.size - 1)
        fun y(kg: Double) = margin + ((high - kg) / span).toFloat() * (size.height - 2 * margin)
        trend.points.forEach {
            val days = (it.date.toEpochDay() - first.toEpochDay()).toInt()
            val x = pad + step * (days / 7 + (days % 7 - 3) / 7f * 0.8f)
            drawCircle(colors.outline, 3.dp.toPx(), Offset(x, y(it.kg)))
        }
        val line = Path()
        var started = false
        trend.weeks.forEachIndexed { i, week ->
            val kg = week.kg ?: return@forEachIndexed
            if (started) line.lineTo(pad + step * i, y(kg)) else line.moveTo(pad + step * i, y(kg))
            started = true
        }
        drawPath(line, gym.ink, style = Stroke(3.5.dp.toPx()))
        val square = 10.dp.toPx()
        trend.weeks.forEachIndexed { i, week ->
            val kg = week.kg ?: return@forEachIndexed
            val corner = Offset(pad + step * i - square / 2, y(kg) - square / 2)
            drawRect(if (i == trend.weeks.lastIndex) gym.obi else gym.ink, corner, Size(square, square))
        }
    }
}

@Composable
private fun RegularityStory(frame: Frame, s: WeekSummary) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Slab(0.dp, frame.top + 292.dp, gym.obi, BlockShape(bottomEnd = 36.dp)) {
        Row(
            Modifier.padding(start = 12.dp, end = 12.dp, top = frame.top + 74.dp).height(160.dp)
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Display("${s.days}", condensed(190, 160), color = gym.onObi)
            FitText(leadTitle(s), d3(), Modifier.padding(top = 68.dp), color = gym.onObi, maxLines = 2)
        }
    }
    Area(frame, 300.dp, bottom = 16.dp, start = 12.dp, end = 12.dp) {
        val description = s.grid.joinToString(prefix = "Días entrenados por semana: ") { "${it.days.size}" }
        Column(Modifier.clearAndSetSemantics { contentDescription = description }) {
            Row(Modifier.fillMaxWidth().padding(start = 48.dp)) {
                repeat(7) {
                    Text(
                        letter(s.start.plusDays(it.toLong())), Modifier.weight(1f),
                        color = colors.onSurfaceVariant, style = small(), textAlign = TextAlign.Center,
                    )
                }
            }
            s.grid.forEachIndexed { i, week ->
                val last = i == s.grid.lastIndex
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        dayDate.format(week.start), Modifier.width(48.dp).padding(start = 4.dp),
                        color = if (last) colors.onBackground else colors.onSurfaceVariant, style = small(), maxLines = 1,
                    )
                    repeat(7) { d ->
                        val done = week.start.plusDays(d.toLong()) in week.days
                        val color = when {
                            !done -> colors.surfaceContainerLow
                            last -> gym.obi
                            else -> gym.ink
                        }
                        Box(Modifier.weight(1f).height(36.dp).clip(SlantParallelogramShape(0.18f)).background(color))
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp, start = 4.dp, end = 4.dp), Alignment.BottomStart) {
            FitText(leadText(s, WeightUnit.KG), lead())
        }
        Spacer(Modifier.height(24.dp))
    }
}

// --- Segunda historia del objetivo ---

@Composable
internal fun SecondStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    when (s.goal) {
        UserGoal.STRENGTH -> MarksStory(frame, s, unit)
        UserGoal.HYPERTROPHY -> LaggingStory(frame, s)
        UserGoal.WEIGHT_LOSS -> KeptStory(frame, s, unit)
        UserGoal.HEALTH, null -> VarietyStory(frame, s)
    }
}

@Composable
private fun LaggingStory(frame: Frame, s: WeekSummary) {
    val colors = MaterialTheme.colorScheme
    val muscle = s.lagging.firstOrNull() ?: return
    MuscleCrop(
        muscle.muscle, left = 8f, width = 84f, height = 100f, above = 48f,
        Modifier.offset(x = (-60).dp + (frame.width - 344.dp) / 2, y = frame.top + 150.dp)
            .wrapContentSize(Alignment.TopStart, unbounded = true).size(560.dp, 667.dp),
    )
    Slab(0.dp, frame.top + 250.dp, colors.surfaceContainerLow, BlockShape(bottomEnd = 36.dp)) {
        FitText(
            secondTitle(s), d2(),
            Modifier.padding(start = 14.dp, end = 14.dp, top = frame.top + 82.dp).height(132.dp), maxLines = 2,
        )
    }
    val low = frame.top + 520.dp + frame.extra
    Slab(low, frame.full - low, colors.surfaceContainerLow, BlockShape(topStart = 36.dp))
    Area(frame, 564.dp + frame.extra, bottom = 8.dp) {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column {
                Display(Fmt.num(muscle.sets, 1), d2())
                Text(SETS_NOW, style = small())
            }
            Column {
                Display(Fmt.num(muscle.average ?: 0.0, 0), d2(), color = colors.onSurfaceVariant)
                Text(SETS_USUAL, color = colors.onSurfaceVariant, style = small())
            }
        }
        secondText(s)?.let { FitText(it, body(), Modifier.weight(1f).padding(top = 10.dp)) }
    }
}

@Composable
private fun MarksStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Slab(0.dp, frame.full, colors.surfaceContainerLow, BlockShape(bottomStart = 464.dp + frame.extra + frame.bottom, bottomEnd = 500.dp + frame.extra + frame.bottom))
    Area(frame, 80.dp, height = 140.dp) { FitText(secondTitle(s), d3(), maxLines = 2) }
    val shown = s.marks.take(3)
    // Con una o dos, como en la maqueta; con tres, a partes iguales.
    val step = if (shown.size < 3) 214.dp + frame.extra / 2 else (495.dp + frame.extra) / 3
    shown.forEachIndexed { i, mark ->
        val top = frame.top + 235.dp + step * i
        val last = i == shown.lastIndex
        val bottom = when {
            !last -> top + step + 36.dp
            shown.size == 1 -> top + 250.dp
            else -> frame.full
        }
        val color = if (i % 2 == 0) gym.obi else colors.surfaceContainerHigh
        val tight = shown.size == 3
        Slab(top, bottom - top, color, BlockShape(topStart = 36.dp, bottomEnd = if (last && shown.size > 1) 0.dp else 36.dp)) {
            val ink = if (i % 2 == 0) gym.onObi else colors.onSurface
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (tight) 40.dp else 56.dp).semantics(mergeDescendants = true) {}) {
                Text(mark.name, color = ink, style = body(bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                FitText(
                    markValue(mark, unit), if (tight) d3() else d2(),
                    Modifier.padding(vertical = if (tight) 2.dp else 8.dp), color = ink, maxLines = 1,
                )
                Text(
                    markBefore(mark, unit), color = if (i % 2 == 0) ink else colors.onSurfaceVariant,
                    style = body(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (last && s.marks.size > shown.size) Text(moreMarks(s.marks.size - shown.size), color = ink, style = small())
            }
        }
    }
}

@Composable
private fun KeptStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Slab(0.dp, frame.top + 250.dp, gym.obi, BlockShape(bottomEnd = 36.dp)) {
        FitText(
            secondTitle(s), d2(),
            Modifier.padding(start = 14.dp, end = 14.dp, top = frame.top + 86.dp).height(132.dp),
            color = gym.onObi, maxLines = 2,
        )
    }
    val lifts = s.lifts.take(3)
    val max = lifts.maxOfOrNull { maxOf(it.oneRepMaxKg, it.averageKg) } ?: return
    Area(frame, 260.dp, bottom = 20.dp) {
        lifts.forEach { lift ->
            Column(Modifier.padding(top = 12.dp, bottom = 8.dp).semantics(mergeDescendants = true) {}) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(lift.name, Modifier.weight(1f).alignByBaseline(), style = body(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Display(liftValue(lift.oneRepMaxKg, unit), d4(), Modifier.alignByBaseline())
                }
                Spacer(Modifier.height(7.dp))
                Bar((lift.oneRepMaxKg / max).toFloat() * 0.97f, 16.dp, 7.dp, gym.ink)
                Spacer(Modifier.height(3.dp))
                Bar((lift.averageKg / max).toFloat() * 0.97f, 8.dp, 4.dp, colors.outline)
                Text(liftAverage(lift.averageKg, unit), Modifier.padding(top = 5.dp), color = colors.onSurfaceVariant, style = small())
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomStart) {
            Column {
                secondText(s)?.let { FitText(it, lead(), Modifier.weight(1f, fill = false)) }
                oneRepMaxHint(s.level)?.let { Text(it, Modifier.padding(top = 4.dp), color = colors.onSurfaceVariant, style = small()) }
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float, height: Dp, cut: Dp, color: Color) {
    val shape = PolygonShape { size ->
        listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(size.width - cut.toPx(), size.height), Offset(0f, size.height))
    }
    Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).clip(shape).background(color))
}

@Composable
private fun VarietyStory(frame: Frame, s: WeekSummary) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Area(frame, 80.dp, height = 60.dp) { FitText(secondTitle(s), d3(), maxLines = 2) }
    val heights = listOf(138.dp, 126.dp, 118.dp, 108.dp, 106.dp)
    val fills = listOf(gym.obi, gym.ink, colors.surfaceContainerHigh, colors.surfaceContainerLow, colors.surfaceContainerHigh)
    val inks = listOf(gym.onObi, gym.onInk, colors.onSurface, colors.onSurface, colors.onSurface)
    var y = frame.top + 140.dp
    s.variety.take(5).forEachIndexed { i, v ->
        val last = i == 4
        val h = heights[i] + frame.extra / 5
        Slab(y, h, fills[i], BlockShape(topStart = 36.dp, bottomEnd = if (last) 0.dp else 36.dp)) {
            Row(
                Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp).fillMaxWidth().semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val ink = if (!v.done && i > 1) colors.onSurfaceVariant else inks[i]
                Display(v.kind.label, d3(), Modifier.alignByBaseline(), color = ink)
                Display(varietyValue(v), d4(), Modifier.alignByBaseline().offset(y = (-7).dp), color = ink)
            }
        }
        y += h - 26.dp
    }
    val from = y + 32.dp
    secondText(s)?.let {
        Box(
            Modifier.offset(y = from).fillMaxWidth().height((frame.top + frame.height - from - 8.dp).coerceAtLeast(0.dp))
                .padding(horizontal = 16.dp),
        ) { FitText(it, lead()) }
    }
}

// --- Pasos ---

@Composable
internal fun StepsStory(frame: Frame, steps: WeekSteps) {
    val gym = MaterialTheme.gym
    Slab(0.dp, frame.top + 316.dp, gym.obi, BlockShape(bottomEnd = 60.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = frame.top + 80.dp)) {
            FitText(stepsTitle(steps), d3(), Modifier.height(84.dp), color = gym.onObi, maxLines = 2)
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                FitText(
                    Fmt.big(steps.average.toDouble()), condensed(148, 132), Modifier.height(110.dp),
                    color = gym.onObi, maxLines = 1,
                )
                Display("al día", d4(), color = gym.onObi)
            }
        }
    }
    Area(frame, 332.dp, bottom = 16.dp) {
        StepBars(steps.days, Modifier.weight(1f))
        Spacer(Modifier.height(18.dp))
        FitText(stepsText(steps), lead(), Modifier.height(104.dp))
    }
}

/** Una barra por día, con la del mejor en obi. */
@Composable
private fun StepBars(days: List<DaySteps>, modifier: Modifier) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val light = colors.background.luminance() > 0.5f
    val max = days.maxOf { it.steps ?: 0L }.coerceAtLeast(1L)
    val best = days.filter { it.steps != null }.maxByOrNull { it.steps!! }
    val description = days.joinToString(prefix = "Pasos por día: ") { day ->
        val name = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, Fmt.locale)
        "$name ${day.steps?.let { Fmt.big(it.toDouble()) } ?: "sin datos"}"
    }
    val slant = PolygonShape { size ->
        val dx = 6.dp.toPx()
        listOf(Offset(dx, 0f), Offset(size.width, 0f), Offset(size.width - dx, size.height), Offset(0f, size.height))
    }
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        // Lo que ocupan la cifra y la letra del día.
        val tallest = (maxHeight - 56.dp).coerceAtLeast(0.dp)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { day ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val value = day.steps
                    FitText(
                        value?.let(::compact) ?: "–", d5(), Modifier.padding(bottom = 4.dp),
                        color = if (value == null) colors.onSurfaceVariant else colors.onBackground,
                        maxLines = 1, align = TextAlign.Center,
                    )
                    if (value != null) {
                        val top = day == best
                        Box(
                            Modifier.fillMaxWidth().height((tallest * (value.toFloat() / max)).coerceAtLeast(2.dp))
                                .clip(slant).background(if (top) gym.obi else gym.ink)
                                // Sobre papel el obi se pierde sin contorno.
                                .then(if (top && light) Modifier.border(1.5.dp, colors.onSurface, slant) else Modifier),
                        )
                    }
                    Text(letter(day.date), Modifier.padding(top = 5.dp), color = colors.onSurfaceVariant, style = small())
                }
            }
        }
    }
}

// --- Consejo ---

@Composable
internal fun AdviceStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    val gym = MaterialTheme.gym
    val advice = adviceText(s.tip, unit)
    Slab(0.dp, frame.full, gym.ink, BlockShape())
    Area(frame, 92.dp, height = 270.dp + frame.extra, start = 13.dp, end = 13.dp) {
        Text(ADVICE_HEADER, Modifier.padding(start = 3.dp), color = gym.onInk, style = body(bold = true))
        Spacer(Modifier.height(12.dp))
        FitText(advice.title, d1(), Modifier.weight(1f), color = gym.onInk, maxLines = 2)
    }
    val low = frame.top + 372.dp + frame.extra
    Slab(low, frame.full - low, gym.obi, BlockShape(topStart = 72.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 20.dp, top = 96.dp, bottom = 16.dp + frame.bottom)) {
            CompositionLocalObi {
                FitText(advice.phrase, d4(), Modifier.heightIn(max = 120.dp))
                Spacer(Modifier.height(16.dp))
                FitText(advice.detail, lead(), Modifier.weight(1f, fill = false))
            }
        }
    }
}

@Composable
private fun CompositionLocalObi(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides MaterialTheme.gym.onObi, content = content)
}
