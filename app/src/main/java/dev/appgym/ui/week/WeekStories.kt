package dev.appgym.ui.week

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import dev.appgym.domain.SETS_NOW
import dev.appgym.domain.SETS_USUAL
import dev.appgym.domain.TrainedWeek
import dev.appgym.domain.UserGoal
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
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.Illustration
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.photo
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.figure.FigureGrays
import dev.appgym.ui.figure.FigureLook
import dev.appgym.ui.figure.Framing
import dev.appgym.ui.figure.LoadLegend
import dev.appgym.ui.figure.MuscleZone
import dev.appgym.ui.figure.SpinningFigure
import dev.appgym.ui.figure.physique
import dev.appgym.ui.theme.gym
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private val dayDate = DateTimeFormatter.ofPattern("d/M", Fmt.locale)
private val monthDate = DateTimeFormatter.ofPattern("d MMM", Fmt.locale)

private fun compact(steps: Long): String = if (steps < 1000) "$steps" else "${Fmt.num(steps / 1000.0, 1)}k"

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
    Area(frame, 82.dp, bottom = 40.dp) {
        BigTitle(coverTitle(s.kind), maxHeight = 260.dp, cap = 180.dp)
        Spacer(Modifier.height(18.dp))
        FitText(coverReason(s), lead(), Modifier.weight(1f))
        Spacer(Modifier.height(18.dp))
        WeekDays(s.grid.last(), Modifier.height(170.dp + frame.extra / 2))
    }
}

/** Los siete días de la semana en columnas altas, con los entrenados en obi. */
@Composable
private fun WeekDays(week: TrainedWeek, modifier: Modifier) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val trained = week.days.size
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$trained días entrenados" },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(7) { i ->
            val date = week.start.plusDays(i.toLong())
            val done = date in week.days
            Box(
                Modifier.weight(1f).fillMaxHeight().background(if (done) gym.obi else colors.surfaceContainer),
                contentAlignment = Alignment.BottomStart,
            ) {
                Display(letter(date), d4(), Modifier.padding(start = 7.dp, bottom = 8.dp), color = if (done) gym.onObi else colors.onSurfaceVariant)
            }
        }
    }
}

// --- Tu semana ---

@Composable
internal fun FiguresStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    val colors = MaterialTheme.colorScheme
    val muted = colors.onSurfaceVariant
    Area(frame, 82.dp, bottom = 22.dp, start = 14.dp, end = 14.dp) {
        BigTitle(weekTitle(s), Modifier.padding(horizontal = 2.dp), maxHeight = 96.dp)
        Bars(s, Modifier.weight(1f))
        val (before, now) = weekBarsCaption(s)
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, top = 7.dp, end = 2.dp), Arrangement.SpaceBetween) {
            Text(before.orEmpty(), color = muted, style = small())
            Text(now, style = small().copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
        }
        Spacer(Modifier.height(18.dp))
        Rule()
        Spacer(Modifier.height(17.dp))
        Column(Modifier.padding(horizontal = 2.dp)) {
            weekAverageText(s)?.let {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.SpaceBetween) {
                    Text(it, color = muted, style = small())
                    Text(AVERAGE_CAPTION, color = muted, style = small())
                }
            }
            weekRows(s, unit).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().ruleBottom(colors.outlineVariant).padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
    BoxWithConstraints(modifier.fillMaxWidth().padding(top = 12.dp).clearAndSetSemantics { contentDescription = description }) {
        val tallest = maxHeight - 72.dp
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            if (weeks.size == 1) Spacer(Modifier.weight(4f))
            weeks.forEachIndexed { i, figures ->
                val last = i == weeks.lastIndex
                val height = if (max > 0) tallest * (s.metric.of(figures) / max).toFloat() else 0.dp
                Column(Modifier.weight(if (last) 1.75f else 1f)) {
                    FitText(
                        metricValue(s.metric, figures),
                        if (last) d2() else d5(),
                        Modifier.padding(bottom = if (last) 6.dp else 5.dp),
                        color = if (last) colors.onBackground else colors.onSurfaceVariant,
                        maxLines = 1,
                        align = TextAlign.Center,
                    )
                    Box(
                        Modifier.fillMaxWidth().height(height)
                            .background(if (last) gym.obi else colors.outline)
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
    Area(frame, 80.dp, height = 156.dp) {
        BigTitle(leadTitle(s), maxHeight = 64.dp)
        Spacer(Modifier.height(8.dp))
        BigNumber(bigWeight(lift.oneRepMaxKg, data.unit), unit = data.unit.label, size = 104.dp)
    }
    if (drawing != null) Slab(frame.top + 242.dp, 228.dp + frame.extra, gym.obi) {
        Illustration(
            drawing, onObi = true,
            // De lado a lado: los dibujos llegan al borde de su cuadro y dentro de la franja se vería el corte.
            Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(frame.width),
            small = false,
        )
    }
    Area(frame, 483.dp + frame.extra, bottom = 10.dp) {
        FitText(leadText(s, data.unit), lead(), Modifier.weight(1f, fill = false))
        Spacer(Modifier.height(14.dp))
        s.lifts.drop(1).take(3).forEach { other ->
            Row(
                Modifier.fillMaxWidth().ruleTop(colors.outlineVariant).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
    val worked = s.muscles.filter { it.sets > 0 }
    val figure = 330.dp + frame.extra
    Area(frame, 78.dp, height = frame.height - 78.dp - figure) {
        FitText(leadTitle(s), d3(), Modifier.height(90.dp), maxLines = 2)
        FitText(leadText(s, WeightUnit.KG), body(), Modifier.weight(1f).padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            worked.take(4).forEach { m ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(m.muscle.label, style = small(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Display(Fmt.num(m.sets, 1), d4(), Modifier.alignByBaseline())
                        m.average?.let { Display(Fmt.num(it, 0), d5(), Modifier.alignByBaseline(), color = colors.onSurfaceVariant) }
                    }
                }
            }
        }
        LoadLegend(Modifier.padding(top = 12.dp, bottom = 14.dp))
    }
    MuscleZone(
        worked.associate { it.muscle to it.sets }, Modifier.offset(y = frame.top + frame.height - figure),
        height = figure + frame.bottom, both = true, legend = false,
    )
}

@Composable
private fun WeightStory(frame: Frame, s: WeekSummary, unit: WeightUnit) {
    val colors = MaterialTheme.colorScheme
    val trend = s.weight ?: return
    Slab(0.dp, frame.top + 300.dp, colors.background, Modifier.ruleBottom(colors.outlineVariant)) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = frame.top + 80.dp)) {
            Box(Modifier.height(100.dp), Alignment.BottomStart) { BigTitle(leadTitle(s), maxHeight = 100.dp) }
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

/** Media de cada semana en línea y cuadrados; las pesadas sueltas, en cuadraditos grises. */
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
            val dot = 5.dp.toPx()
            drawRect(colors.outline, Offset(x - dot / 2, y(it.kg) - dot / 2), Size(dot, dot))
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
    Area(frame, 74.dp, height = 210.dp, start = 12.dp, end = 12.dp) {
        Row(
            Modifier.height(160.dp).semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Display("${s.days}", condensed(190, 160))
            BigTitle(leadTitle(s), Modifier.weight(1f).padding(top = 56.dp), maxHeight = 100.dp)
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
                        Box(Modifier.weight(1f).height(36.dp).padding(horizontal = 1.5.dp).background(color))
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
    val low = frame.top + 530.dp + frame.extra
    val camera = Framing.closeUp(muscle.muscle).let { it.copy(height = it.height * 1.5f) }
    SpinningFigure(
        FigureLook(
            physique(), listOf(camera), mapOf(muscle.muscle to MaterialTheme.gym.load.first()),
            FigureGrays.onAccent.skin, FigureGrays.onAccent.idle,
        ),
        muscle.muscle.label,
        Modifier.offset(y = frame.top + 230.dp).fillMaxWidth().height(low - frame.top - 230.dp).background(MaterialTheme.gym.obi),
    )
    Slab(0.dp, frame.top + 230.dp, colors.background) {
        BigTitle(secondTitle(s), Modifier.padding(start = 14.dp, end = 14.dp, top = frame.top + 82.dp), maxHeight = 132.dp)
    }
    Area(frame, 548.dp + frame.extra, bottom = 8.dp) {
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
    Area(frame, 80.dp, height = 140.dp) { BigTitle(secondTitle(s), maxHeight = 140.dp) }
    val shown = s.marks.take(3)
    // Con una o dos, como en la maqueta; con tres, a partes iguales.
    val step = if (shown.size < 3) 214.dp + frame.extra / 2 else (495.dp + frame.extra) / 3
    // Franjas contiguas: obi, tinta y el fondo de la página.
    val fills = listOf(gym.obi, gym.ink, colors.background)
    val inks = listOf(gym.onObi, gym.onInk, colors.onBackground)
    shown.forEachIndexed { i, mark ->
        val top = frame.top + 235.dp + step * i
        val last = i == shown.lastIndex
        val height = if (last && shown.size > 1) frame.full - top else step
        val tight = shown.size == 3
        Slab(top, height, fills[i]) {
            val ink = inks[i]
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (tight) 22.dp else 32.dp).semantics(mergeDescendants = true) {}) {
                Text(mark.name, color = ink, style = body(bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                FitText(
                    markValue(mark, unit), if (tight) d3() else d2(),
                    Modifier.padding(vertical = if (tight) 2.dp else 8.dp), color = ink, maxLines = 1,
                )
                Text(
                    markBefore(mark, unit), color = if (i == 2) colors.onSurfaceVariant else ink,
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
    Area(frame, 82.dp, height = 160.dp) { BigTitle(secondTitle(s), maxHeight = 150.dp) }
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
                Bar((lift.oneRepMaxKg / max).toFloat() * 0.97f, 16.dp, gym.obi)
                Spacer(Modifier.height(3.dp))
                Bar((lift.averageKg / max).toFloat() * 0.97f, 8.dp, colors.outline)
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
private fun Bar(fraction: Float, height: Dp, color: Color) {
    Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).background(color))
}

@Composable
private fun VarietyStory(frame: Frame, s: WeekSummary) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Area(frame, 80.dp, height = 60.dp) { BigTitle(secondTitle(s), maxHeight = 60.dp) }
    // La última franja es algo más alta: cierra la pila.
    val heights = listOf(112.dp, 100.dp, 92.dp, 82.dp, 106.dp)
    val fills = listOf(gym.obi, gym.ink, colors.background, colors.background, colors.background)
    val inks = listOf(gym.onObi, gym.onInk, colors.onBackground, colors.onBackground, colors.onBackground)
    var y = frame.top + 140.dp
    s.variety.take(5).forEachIndexed { i, v ->
        val h = heights[i] + frame.extra / 5
        val rules = if (i < 2) Modifier else Modifier.ruleTop(colors.outlineVariant)
        Slab(y, h, fills[i], if (i == 4) rules.ruleBottom(colors.outlineVariant) else rules) {
            Row(
                Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp).fillMaxWidth().semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val ink = if (!v.done && i > 1) colors.onSurfaceVariant else inks[i]
                Display(v.kind.label, d3(), Modifier.alignByBaseline(), color = ink)
                Display(varietyValue(v), d4(), Modifier.alignByBaseline().offset(y = (-7).dp), color = ink)
            }
        }
        y += h
    }
    val from = y + 8.dp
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
    Area(frame, 80.dp, height = 240.dp) {
        BigTitle(stepsTitle(steps), maxHeight = 110.dp)
        Spacer(Modifier.height(16.dp))
        BigNumber(Fmt.big(steps.average.toDouble()), unit = "al día", size = 120.dp)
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
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        // Lo que ocupan la cifra y la letra del día.
        val tallest = (maxHeight - 56.dp).coerceAtLeast(0.dp)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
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
                                .background(if (top) gym.obi else gym.ink)
                                // Sobre papel el obi se pierde sin contorno.
                                .then(if (top && light) Modifier.border(1.5.dp, colors.onSurface) else Modifier),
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
    Area(frame, 92.dp, height = 290.dp + frame.extra, start = 13.dp, end = 13.dp) {
        Text(ADVICE_HEADER, Modifier.padding(start = 3.dp), style = body(bold = true))
        Spacer(Modifier.height(12.dp))
        // El titular se apoya en la franja obi.
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomStart) {
            BigTitle(advice.title, maxHeight = 230.dp)
        }
    }
    val low = frame.top + 400.dp + frame.extra
    Slab(low, frame.full - low, gym.obi) {
        Column(Modifier.padding(start = 16.dp, end = 20.dp, top = 28.dp, bottom = 16.dp + frame.bottom)) {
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
