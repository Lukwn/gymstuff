package dev.appgym.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Fmt
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.monthGrid
import dev.appgym.domain.weekDays
import dev.appgym.ui.components.Panel
import dev.appgym.ui.workout.noPadding
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private val monthFormat = DateTimeFormatter.ofPattern("LLLL yyyy", Fmt.locale)
private val dayFormat = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Fmt.locale)

internal fun monthTitle(month: YearMonth): String = month.format(monthFormat).replaceFirstChar { it.uppercase(Fmt.locale) }

/** Mes con los entrenos marcados; se cambia con las flechas o deslizando. */
@Composable
internal fun Calendar(
    month: YearMonth,
    selected: LocalDate,
    firstDay: Int,
    days: Map<LocalDate, List<WorkoutItem>>,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val current by rememberUpdatedState(month)
    val change by rememberUpdatedState(onMonth)
    val today = LocalDate.now()
    Panel(padding = noPadding) {
        Column(
            Modifier.padding(bottom = 8.dp).pointerInput(Unit) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        if (drag > 56.dp.toPx()) change(current.minusMonths(1))
                        if (drag < -56.dp.toPx()) change(current.plusMonths(1))
                    },
                ) { _, amount -> drag += amount }
            }
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ onMonth(month.minusMonths(1)) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Mes anterior") }
                Text(monthTitle(month), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                IconButton({ onMonth(month.plusMonths(1)) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Mes siguiente") }
            }
            Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                weekDays(firstDay).forEach {
                    Text(
                        it.getDisplayName(TextStyle.NARROW, Fmt.locale),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            monthGrid(month, firstDay).chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        if (date == null) Box(Modifier.weight(1f))
                        else DayCell(date, date == selected, date == today, days[date].orEmpty(), Modifier.weight(1f)) { onDay(date) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    selected: Boolean,
    today: Boolean,
    items: List<WorkoutItem>,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val done = items.any { it.workout.status != WorkoutStatus.PLANNED }
    val planned = items.any { it.workout.status == WorkoutStatus.PLANNED }
    val description = listOfNotNull(
        date.format(dayFormat),
        "hoy".takeIf { today },
        "con entreno".takeIf { done },
        "con entreno planificado".takeIf { planned },
    ).joinToString()
    Box(
        modifier.height(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .selectable(selected, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        val mark = when {
            done -> Modifier.background(colors.primary, CircleShape)
            planned -> Modifier.border(2.dp, colors.primary, CircleShape)
            else -> Modifier
        }
        Box(Modifier.size(36.dp).then(mark), contentAlignment = Alignment.Center) {
            Text(
                "${date.dayOfMonth}",
                Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    done -> colors.onPrimary
                    today -> colors.primary
                    else -> colors.onSurface
                },
            )
        }
        if (today) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp).size(width = 14.dp, height = 3.dp).background(colors.primary, CircleShape))
    }
}
