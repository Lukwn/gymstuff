package dev.appgym.ui.health

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.appgym.data.repo.HealthGlance
import dev.appgym.domain.DaySteps
import dev.appgym.domain.Fmt
import dev.appgym.domain.WeightUnit
import dev.appgym.ui.components.LocalRailInset
import dev.appgym.ui.theme.PolygonShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.overlapSlantStart

private val HealthGlance.stepDays get() = steps?.takeIf { days -> days.any { it.steps != null } }

internal val HealthGlance.hasData get() = stepDays != null || weight != null

/** La franja de Salud de Inicio: pasos de hoy y último peso, con un corte en diagonal. */
@Composable
internal fun HealthStrip(glance: HealthGlance, unit: WeightUnit, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val rail = LocalRailInset.current
    val days = glance.stepDays
    val weight = glance.weight
    val description = listOfNotNull(
        "Salud",
        days?.let { d -> "Pasos de hoy: ${d.last().steps?.let { Fmt.big(it.toDouble()) } ?: "sin datos"}" },
        weight?.let { "Último peso: ${Fmt.weight(it.kg, unit)}, ${Fmt.day(it.time)}" },
    ).joinToString(". ")
    val left = PolygonShape { size ->
        listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(size.width - 25.dp.toPx(), size.height), Offset(0f, size.height))
    }
    val right = PolygonShape { size ->
        listOf(Offset(25.dp.toPx(), 0f), Offset(size.width, 0f), Offset(size.width, size.height), Offset(0f, size.height))
    }
    Box(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Abrir Salud", onClick = onOpen)
            .semantics { contentDescription = description },
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 104.dp).clearAndSetSemantics {}) {
            if (days != null) StepsSide(
                days,
                Modifier.weight(1f).fillMaxHeight(),
                if (weight != null) left else null,
                end = if (weight != null) 30.dp else 16.dp + rail,
            )
            if (weight != null) {
                val both = days != null
                Column(
                    (if (both) Modifier.widthIn(min = 122.dp + rail).overlapSlantStart(20.dp).clip(right) else Modifier.weight(1f))
                        .fillMaxHeight()
                        .background(colors.surfaceContainerHigh)
                        .padding(start = if (both) 30.dp else 16.dp, end = 12.dp + rail, top = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Último peso", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                    Text(Fmt.weight(weight.kg, unit), style = MaterialTheme.typography.headlineLarge, maxLines = 1)
                    Text(Fmt.day(weight.time), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StepsSide(days: List<DaySteps>, modifier: Modifier, shape: Shape?, end: Dp) {
    val colors = MaterialTheme.colorScheme
    Row(
        (if (shape != null) modifier.clip(shape) else modifier)
            .background(colors.surfaceContainerLow)
            .padding(start = 16.dp, end = end, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column {
            Text("Pasos de hoy", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
            Text(
                days.last().steps?.let { Fmt.big(it.toDouble()) } ?: "–",
                style = MaterialTheme.typography.displayMedium,
                maxLines = 1,
            )
        }
        MiniBars(days, Modifier.weight(1f).height(56.dp))
    }
}

@Composable
private fun MiniBars(days: List<DaySteps>, modifier: Modifier) {
    val obi = MaterialTheme.gym.obi
    val gray = MaterialTheme.colorScheme.outline
    // Sobre papel el obi se pierde sin contorno.
    val edge = MaterialTheme.colorScheme.onSurface.takeIf { MaterialTheme.colorScheme.background.luminance() > 0.5f }
    Canvas(modifier) {
        val max = days.maxOf { it.steps ?: 0L }.coerceAtLeast(1L)
        val gap = 3.dp.toPx()
        val width = ((size.width - gap * 6) / 7).coerceIn(0f, 12.dp.toPx())
        val start = size.width - width * 7 - gap * 6
        days.forEachIndexed { i, day ->
            val steps = day.steps ?: return@forEachIndexed
            val height = (size.height * steps / max).coerceAtLeast(2.dp.toPx())
            val at = Offset(start + i * (width + gap), size.height - height)
            val today = i == days.lastIndex
            drawRect(if (today) obi else gray, at, Size(width, height))
            if (today && edge != null) drawRect(edge, at, Size(width, height), style = Stroke(1.dp.toPx()))
        }
    }
}
