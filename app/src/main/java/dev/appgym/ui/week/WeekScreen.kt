package dev.appgym.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.App
import dev.appgym.app
import dev.appgym.data.db.Exercise
import dev.appgym.domain.SHARE_HEADER
import dev.appgym.domain.WeekStory
import dev.appgym.domain.WeekSummary
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.storyLabel
import dev.appgym.domain.weekRangeLong
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.theme.PolygonShape
import dev.appgym.ui.theme.gym
import java.time.LocalDate
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Lo que necesitan las historias; [summary] null = esa semana no hay entrenos. */
internal class WeekData(val summary: WeekSummary?, val unit: WeightUnit, val featured: Exercise?)

private class WeekVm(app: App, start: LocalDate) : ViewModel() {
    // Con tope y una sola vez: el número de historias no cambia con el resumen ya abierto.
    private val steps = flow { emit(withTimeoutOrNull(2_000) { app.health.stepsAround(start) }.orEmpty()) }

    val state = combine(app.week.summary(start, steps), app.settings.flow, app.db.exercises().all()) { s, settings, exercises ->
        val id = s?.lifts?.firstOrNull()?.exerciseId
        WeekData(s, settings.weightUnit, exercises.firstOrNull { it.id == id })
    }.state(null)
}

@Composable
internal fun WeekScreen(start: LocalDate, onClose: () -> Unit) {
    val app = LocalContext.current.app
    val vm = appViewModel(key = "week$start") { WeekVm(it, start) }
    val data by vm.state.collectAsStateWithLifecycle()

    // Abrir la última semana completa la da por vista.
    LaunchedEffect(start) {
        if (start == app.week.lastWeekStart(LocalDate.now(), app.settings.get().firstDayOfWeek)) app.week.markSeen(start)
    }

    val loaded = data ?: return Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { Loading() }
    val s = loaded.summary ?: return Screen(weekRangeLong(start), onBack = onClose) { padding ->
        Box(Modifier.padding(padding)) {
            EmptyState(
                Icons.Outlined.DateRange, "Semana sin entrenos",
                "No hay nada que resumir. Entrena y aquí verás cómo te ha ido.",
            )
        }
    }
    Stories(s, loaded, onClose)
}

@Composable
private fun Stories(s: WeekSummary, data: WeekData, onClose: () -> Unit) {
    val pager = rememberPagerState { s.stories.size }
    val scope = rememberCoroutineScope()
    fun go(page: Int) {
        if (page in s.stories.indices) scope.launch { pager.scrollToPage(page) }
    }
    StatusIcons(headerColor(s.stories[pager.currentPage], s))
    Poster { frame ->
        HorizontalPager(pager, Modifier.fillMaxSize()) { index ->
            val story = s.stories[index]
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                // Debajo de la historia: los toques que nada recoge pasan de página.
                Row(Modifier.fillMaxWidth().offset(y = frame.top + 70.dp).height(frame.height - 70.dp + frame.bottom)) {
                    TapZone("Anterior", Modifier.weight(1f)) { go(index - 1) }
                    TapZone("Siguiente", Modifier.weight(2f)) { go(index + 1) }
                }
                when (story) {
                    WeekStory.COVER -> CoverStory(frame, s)
                    WeekStory.WEEK -> FiguresStory(frame, s, data.unit)
                    WeekStory.LEAD -> LeadStory(frame, s, data)
                    WeekStory.SECOND -> SecondStory(frame, s, data.unit)
                    WeekStory.STEPS -> s.steps?.let { StepsStory(frame, it) }
                    WeekStory.ADVICE -> AdviceStory(frame, s, data.unit)
                    WeekStory.SHARE -> ShareStory(frame, s, data.unit)
                }
                val title = if (story == WeekStory.SHARE) SHARE_HEADER else weekRangeLong(s.start)
                Header(frame, index, s.stories.size, title, storyLabel(story, s.goal), headerColor(story, s), onClose)
            }
        }
    }
}

@Composable
private fun TapZone(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.fillMaxHeight()
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
    )
}

/** El color sobre el fondo que queda arriba de cada historia. */
@Composable
private fun headerColor(story: WeekStory, s: WeekSummary): Color {
    val gym = MaterialTheme.gym
    val plain = MaterialTheme.colorScheme.onBackground
    return when {
        story == WeekStory.COVER -> gym.onObi
        story == WeekStory.STEPS -> gym.onObi
        story == WeekStory.ADVICE -> gym.onInk
        story == WeekStory.LEAD && obiLead(s.goal) -> gym.onObi
        story == WeekStory.SECOND && obiSecond(s.goal) -> gym.onObi
        else -> plain
    }
}

@Composable
private fun Header(
    frame: Frame, index: Int, count: Int, title: String, story: String, color: Color, onClose: () -> Unit,
) {
    Box(Modifier.offset(y = frame.top)) {
        Segments(index, count, color)
        Row(
            Modifier.padding(start = 16.dp, top = 24.dp, end = 4.dp).height(frame.touch).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                Modifier.weight(1f).semantics { contentDescription = "$title. $story, ${index + 1} de $count" },
                color = color,
                style = body(14, 20, bold = true),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                Modifier.size(frame.touch).clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Close, "Cerrar", Modifier.size(24.dp), tint = color) }
        }
    }
}

/** Los tramos inclinados que dicen por dónde se va. */
@Composable
internal fun Segments(index: Int, count: Int, color: Color) {
    val slant = PolygonShape { s ->
        val dx = 3.dp.toPx()
        listOf(
            androidx.compose.ui.geometry.Offset(dx, 0f), androidx.compose.ui.geometry.Offset(s.width + dx, 0f),
            androidx.compose.ui.geometry.Offset(s.width - dx, s.height), androidx.compose.ui.geometry.Offset(-dx, s.height),
        )
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(count) { i ->
            Box(Modifier.weight(1f).height(5.dp).clip(slant).background(color.copy(alpha = if (i <= index) 1f else 0.25f)))
        }
    }
}
