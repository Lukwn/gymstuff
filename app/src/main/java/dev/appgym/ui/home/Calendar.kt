package dev.appgym.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import dev.appgym.domain.Fmt
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.monthGrid
import dev.appgym.domain.weekDays
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.theme.gym
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private val monthName = DateTimeFormatter.ofPattern("LLLL", Fmt.locale)
private val monthFormat = DateTimeFormatter.ofPattern("LLLL yyyy", Fmt.locale)
private val dayFormat = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Fmt.locale)

internal fun monthTitle(month: YearMonth): String = month.format(monthFormat).replaceFirstChar { it.uppercase(Fmt.locale) }

private val CellGap = 3.dp
private val CellPadding = 5.dp

/** La letra de cada día sobre su columna; las celdas ya dicen su fecha. */
@Composable
private fun WeekdayLetters(firstDay: Int) {
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(CellGap)) {
        weekDays(firstDay).forEach {
            Text(
                it.getDisplayName(TextStyle.NARROW, Fmt.locale),
                Modifier.weight(1f).padding(start = CellPadding),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** El mes en casillas, con los entrenos marcados; se cambia con las flechas o deslizando. */
@Composable
internal fun Calendar(
    month: YearMonth,
    selected: LocalDate,
    firstDay: Int,
    days: Map<LocalDate, List<WorkoutItem>>,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
    top: Dp = 28.dp,
) {
    val current by rememberUpdatedState(month)
    val change by rememberUpdatedState(onMonth)
    val today = LocalDate.now()
    Column(
        Modifier.fillMaxWidth().pointerInput(Unit) {
            var drag = 0f
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = {
                    if (drag > 56.dp.toPx()) change(current.minusMonths(1))
                    if (drag < -56.dp.toPx()) change(current.plusMonths(1))
                },
            ) { _, amount -> drag += amount }
        }.padding(top = top)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = Gutter, end = 4.dp, bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
            // El año solo hace falta cuando no es este.
            BigTitle(if (month.year == today.year) month.format(monthName) else monthTitle(month), Modifier.weight(1f), maxHeight = 72.dp)
            IconButton({ onMonth(month.minusMonths(1)) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Mes anterior") }
            IconButton({ onMonth(month.plusMonths(1)) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Mes siguiente") }
        }
        Column(Modifier.padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(CellGap)) {
            WeekdayLetters(firstDay)
            monthGrid(month, firstDay).chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(CellGap)) {
                    week.forEach { date ->
                        if (date == null) Spacer(Modifier.weight(1f))
                        else DayCell(date, date == selected, date == today, days[date].orEmpty(), Modifier.weight(1f)) { onDay(date) }
                    }
                }
            }
        }
    }
}

/**
 * Una casilla: llena de acento si hay entreno, con borde de acento si está planificado; hoy va enmarcado en tinta y la
 * elegida, con el número en un bloque de tinta.
 */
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
    val gym = MaterialTheme.gym
    val done = items.any { it.workout.status != WorkoutStatus.PLANNED }
    val planned = items.any { it.workout.status == WorkoutStatus.PLANNED }
    val description = listOfNotNull(
        date.format(dayFormat),
        "hoy".takeIf { today },
        "con entreno".takeIf { done },
        "con entreno planificado".takeIf { planned },
    ).joinToString()
    // Con la letra muy grande, el número sigue cabiendo en la celda.
    val size = with(LocalDensity.current) { min(24.sp.toDp(), 30.dp).toSp() }
    Box(
        modifier
            .aspectRatio(1f)
            .background(if (done) gym.obi else colors.surfaceContainer)
            .selectable(selected, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        if (planned && !done) Box(Modifier.fillMaxSize().border(2.dp, gym.obi))
        if (today) Box(Modifier.fillMaxSize().border(3.dp, gym.ink))
        Text(
            "${date.dayOfMonth}",
            Modifier
                .align(Alignment.BottomStart)
                .background(if (selected) gym.ink else Color.Transparent)
                .padding(CellPadding)
                .clearAndSetSemantics {},
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = size, lineHeight = size),
            color = when {
                selected -> gym.onInk
                done -> gym.onObi
                today || planned -> colors.onSurface
                else -> colors.onSurfaceVariant
            },
        )
    }
}
