package dev.appgym.ui.health

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.appgym.data.repo.StepsWeek
import dev.appgym.domain.DaySteps
import dev.appgym.domain.Fmt
import dev.appgym.domain.summarize
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.theme.gym

private val BarHeight = 150.dp

@Composable
internal fun StepsToday(week: StepsWeek) {
    val today = week.days.last()
    val average = summarize(week.days, today.date).average
    Column(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 12.dp)) {
        BigNumber(today.steps?.let { Fmt.big(it.toDouble()) } ?: "–")
        Text(
            listOfNotNull(
                if (today.steps != null) "pasos hoy" else "sin pasos hoy",
                average?.let { "media de ${Fmt.big(it.toDouble())}" },
            ).joinToString(" · "),
            Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.titleSmall,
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
    val max = days.maxOf { it.steps ?: 0L }.coerceAtLeast(1L)
    val description = "Pasos de los últimos 7 días: " + days.joinToString(transform = ::spoken)

    Column(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Gutter).semantics { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            days.forEachIndexed { i, d ->
                val selected = i == picked
                Column(
                    Modifier.weight(1f)
                        .selectable(selected, role = Role.Tab) { picked = i }
                        .semantics { contentDescription = spoken(d) },
                ) {
                    Box(Modifier.height(BarHeight).fillMaxWidth(), Alignment.BottomCenter) {
                        val steps = d.steps
                        if (steps == null) Text("–", style = MaterialTheme.typography.headlineSmall, color = colors.onSurfaceVariant)
                        else {
                            val height = (BarHeight * (steps.toFloat() / max) * grow.value).coerceAtLeast(2.dp)
                            val today = i == days.lastIndex
                            val color = if (today) obi else if (selected) colors.onSurfaceVariant else colors.outline
                            Box(
                                Modifier.fillMaxWidth().height(height).background(color)
                                    // Sobre papel el obi se pierde sin contorno.
                                    .then(if (today && light) Modifier.border(1.5.dp, colors.onSurface) else Modifier),
                            )
                        }
                    }
                    Text(
                        initial(d),
                        Modifier.padding(top = 6.dp),
                        style = label,
                        fontWeight = if (selected) FontWeight.Bold else null,
                        color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        val day = days[picked.coerceIn(days.indices)]
        Text(
            "${Fmt.day(Fmt.startOfDay(day.date))} · ${day.steps?.let { "${Fmt.big(it.toDouble())} pasos" } ?: "sin datos"}",
            Modifier.padding(horizontal = Gutter).padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
internal fun StepsStats(week: StepsWeek) {
    val summary = summarize(week.days, week.days.last().date)
    val rule = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxWidth().ruleTop(rule)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).ruleBottom(rule)) {
            val divider = @Composable { Box(Modifier.width(1.dp).fillMaxHeight().background(rule)) }
            val cell = Modifier.weight(1f).padding(horizontal = Gutter, vertical = 14.dp)
            val best = summary.best
            Stat(
                best?.steps?.let { Fmt.big(it.toDouble()) } ?: "–",
                best?.let { "Mejor · ${weekday(it)}" } ?: "Mejor día",
                cell,
            )
            divider()
            Stat(Fmt.big(summary.total.toDouble()), "Total 7 días", cell)
        }
        if (week.origins.isNotEmpty()) Text(
            "Origen: ${week.origins.joinToString()}",
            Modifier.padding(horizontal = Gutter, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun weekday(day: DaySteps): String =
    Fmt.date(Fmt.startOfDay(day.date), "EEE").removeSuffix(".").replaceFirstChar { it.uppercase(Fmt.locale) }

private fun initial(day: DaySteps): String = Fmt.date(Fmt.startOfDay(day.date), "EEEEE").uppercase(Fmt.locale)

private fun spoken(day: DaySteps): String =
    "${Fmt.date(Fmt.startOfDay(day.date), "EEEE d")}: ${day.steps?.let { "${Fmt.big(it.toDouble())} pasos" } ?: "sin datos"}"
