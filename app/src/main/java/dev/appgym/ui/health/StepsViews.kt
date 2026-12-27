package dev.appgym.ui.health

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.appgym.data.repo.StepsWeek
import dev.appgym.domain.DaySteps
import dev.appgym.domain.Fmt
import dev.appgym.domain.summarize
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Stat
import dev.appgym.ui.theme.PolygonShape
import dev.appgym.ui.theme.SlantBottomShape
import dev.appgym.ui.theme.gym

private val BarHeight = 170.dp

/** Portada a sangre en color obi, como la de Inicio. */
@Composable
internal fun Poster(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(SlantBottomShape())
            .background(MaterialTheme.gym.obi)
            .padding(start = Gutter, end = Gutter, top = 16.dp, bottom = 52.dp),
    ) { content() }
}

@Composable
internal fun StepsPoster(week: StepsWeek) {
    val onObi = MaterialTheme.gym.onObi
    val today = week.days.last()
    val average = summarize(week.days, today.date).average
    Poster {
        Column {
            Text("Pasos de hoy", style = MaterialTheme.typography.labelLarge, color = onObi)
            Huge(today.steps?.let { Fmt.big(it.toDouble()) } ?: "Sin datos", onObi)
            if (average != null) Text(
                "Media de ${Fmt.big(average.toDouble())} al día",
                style = MaterialTheme.typography.headlineSmall,
                color = onObi,
            )
        }
    }
}

/** La cifra tan grande como quepa en una línea. */
@Composable
private fun Huge(text: String, color: Color) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.displayLarge.copy(fontSize = 128.sp, lineHeight = 120.sp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = measurer.measure(text, style, softWrap = false).size.width
        val scale = (constraints.maxWidth * 0.98f / wide).coerceAtMost(1f)
        Text(
            text,
            style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Los 7 días en barras; tocar una enseña su cifra exacta. */
@Composable
internal fun WeekChart(days: List<DaySteps>) {
    var picked by rememberSaveable { mutableIntStateOf(days.lastIndex) }
    var entered by rememberSaveable { mutableStateOf(false) }
    val grow = remember { Animatable(if (entered) 1f else 0f) }
    LaunchedEffect(Unit) {
        grow.animateTo(1f, tween(450))
        entered = true
    }
    val colors = MaterialTheme.colorScheme
    val obi = MaterialTheme.gym.obi
    val light = colors.background.luminance() > 0.5f
    val label = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val max = days.maxOf { it.steps ?: 0L }.coerceAtLeast(1L)
    val description = "Pasos de los últimos 7 días: " + days.joinToString(transform = ::spoken)

    Panel(padding = PaddingValues(vertical = 16.dp)) {
        val day = days[picked.coerceIn(days.indices)]
        Text(
            "${Fmt.day(Fmt.startOfDay(day.date))} · ${day.steps?.let { "${Fmt.big(it.toDouble())} pasos" } ?: "sin datos"}",
            Modifier.padding(horizontal = Gutter).padding(bottom = 12.dp),
            style = MaterialTheme.typography.headlineSmall,
        )
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics { contentDescription = description }) {
            val slot = constraints.maxWidth / days.size
            val values = days.all { d -> d.steps == null || measurer.measure(compact(d.steps), label).size.width <= slot }
            val area = BarHeight + with(density) { label.lineHeight.toDp() } + 4.dp
            Row(Modifier.fillMaxWidth()) {
                days.forEachIndexed { i, d ->
                    val selected = i == picked
                    Column(
                        Modifier.weight(1f)
                            .selectable(selected, role = Role.Tab) { picked = i }
                            .semantics { contentDescription = spoken(d) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            Modifier.height(area).fillMaxWidth(),
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val steps = d.steps
                            if (steps == null) Text("–", style = MaterialTheme.typography.headlineSmall, color = colors.onSurfaceVariant)
                            else {
                                if (values) Text(compact(steps), Modifier.padding(bottom = 4.dp), style = label, maxLines = 1, softWrap = false)
                                val height = (BarHeight * (steps.toFloat() / max) * grow.value).coerceAtLeast(2.dp)
                                val shape = PolygonShape { s ->
                                    val cut = minOf(10.dp.toPx(), s.height)
                                    listOf(Offset(0f, cut), Offset(s.width, 0f), Offset(s.width, s.height), Offset(0f, s.height))
                                }
                                val today = i == days.lastIndex
                                val color = if (today) obi else if (selected) colors.onSurfaceVariant else colors.outline
                                Box(
                                    Modifier.fillMaxWidth().padding(horizontal = 5.dp).height(height).clip(shape).background(color)
                                        // Sobre papel el obi se pierde sin contorno.
                                        .then(if (today && light) Modifier.border(1.5.dp, colors.onSurface, shape) else Modifier),
                                )
                            }
                        }
                        Text(
                            weekday(d),
                            Modifier.padding(top = 6.dp),
                            style = label,
                            fontWeight = if (selected) FontWeight.Bold else null,
                            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Box(
                            Modifier.padding(top = 3.dp).fillMaxWidth().padding(horizontal = 10.dp).height(3.dp)
                                .background(if (selected) colors.onSurface else Color.Transparent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StepsStats(week: StepsWeek) {
    val summary = summarize(week.days, week.days.last().date)
    Column(Modifier.padding(horizontal = Gutter, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat(summary.average?.let { Fmt.big(it.toDouble()) } ?: "–", "Media diaria", Modifier.weight(1f))
            val best = summary.best
            Stat(
                best?.steps?.let { Fmt.big(it.toDouble()) } ?: "–",
                best?.let { "Mejor · ${weekday(it)}" } ?: "Mejor día",
                Modifier.weight(1f),
            )
            Stat(Fmt.big(summary.total.toDouble()), "Total 7 días", Modifier.weight(1f))
        }
        if (week.origins.isNotEmpty()) Text(
            "Origen: ${week.origins.joinToString()}",
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun weekday(day: DaySteps): String =
    Fmt.date(Fmt.startOfDay(day.date), "EEE").removeSuffix(".").replaceFirstChar { it.uppercase(Fmt.locale) }

private fun spoken(day: DaySteps): String =
    "${Fmt.date(Fmt.startOfDay(day.date), "EEEE d")}: ${day.steps?.let { "${Fmt.big(it.toDouble())} pasos" } ?: "sin datos"}"

internal fun compact(steps: Long): String = if (steps < 1000) "$steps" else "${Fmt.num(steps / 1000.0, 1)}k"
