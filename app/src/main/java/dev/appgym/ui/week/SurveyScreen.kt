package dev.appgym.ui.week

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.App
import dev.appgym.app
import dev.appgym.data.repo.AppSettings
import dev.appgym.domain.Level
import dev.appgym.domain.UserGoal
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.theme.BlockShape
import dev.appgym.ui.theme.gym
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

private const val STEPS = 4

private class SurveyData(val settings: AppSettings, val hasWorkouts: Boolean, val usualDays: Int?)

private class SurveyVm(app: App) : ViewModel() {
    /** Los días que se vienen haciendo, si ya hay con qué compararse. */
    private val usual = flow {
        val start = app.week.lastWeekStart(LocalDate.now(), app.settings.get().firstDayOfWeek)
        emit(app.week.summary(start).first()?.average?.days?.roundToInt()?.takeIf { it in 1..7 })
    }

    val state = combine(app.settings.flow, app.db.workouts().headers(), usual) { settings, headers, days ->
        SurveyData(settings, headers.any { it.status == WorkoutStatus.DONE }, days)
    }.state(null)
}

private class Option(val title: String, val detail: String)

private val goals = listOf(
    Option("Fuerza", "Mover más peso en los básicos"),
    Option("Hipertrofia", "Ganar músculo"),
    Option("Bajar de peso", "Sin perder fuerza por el camino"),
    Option("Salud", "Moverme y encontrarme bien"),
)

private val levels = listOf(
    Option("Empiezo ahora", "Menos de seis meses"),
    Option("Ya tengo rodaje", "Entre seis meses y dos años"),
    Option("Llevo años", "Más de dos años"),
)

/** Las cuatro preguntas. Un toque guarda y pasa a la siguiente. */
@Composable
internal fun SurveyScreen(onClose: () -> Unit, onBackup: () -> Unit) {
    val app = LocalContext.current.app
    val vm = appViewModel { SurveyVm(it) }
    val data by vm.state.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }

    fun finish() {
        app.week.finishSurvey()
        onClose()
    }
    fun answer(change: (AppSettings) -> AppSettings) {
        app.scope.launch { app.settings.update(change) }
        if (step == STEPS - 1) finish() else step++
    }
    BackHandler { if (step > 0) step-- else finish() }

    val loaded = data ?: return Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { Loading() }
    val s = loaded.settings
    Poster { frame ->
        when (step) {
            0 -> {
                Question(frame, "¿Qué buscas?", s.goal == null)
                Slabs(
                    frame, goals, listOf(150, 150, 150, 142), s.goal?.ordinal, top = 124.dp,
                    height = frame.height - 124.dp - 88.dp,
                ) { i -> answer { it.copy(goal = UserGoal.entries[i]) } }
                Restore(frame, onBackup)
            }
            1 -> {
                val days = s.weeklyDays ?: loaded.usualDays
                Question(frame, "¿Cuántos días\npor semana?", days == null)
                Days(frame, days) { n -> answer { it.copy(weeklyDays = n) } }
            }
            2 -> {
                Question(frame, "¿Cuánto llevas\nentrenando?", s.level == null)
                Slabs(
                    frame, levels, listOf(150, 185, 254), s.level?.ordinal, top = 176.dp,
                    height = frame.height - 176.dp - 27.dp,
                ) { i -> answer { it.copy(level = Level.entries[i]) } }
            }
            else -> Units(frame, s.weightUnit, loaded.hasWorkouts) { unit -> answer { it.copy(weightUnit = unit) } }
        }
        // Sobre el obi, la cabecera va en su tinta.
        val onObi = step == STEPS - 1 || when (step) {
            0 -> s.goal == null
            1 -> (s.weeklyDays ?: loaded.usualDays) == null
            else -> s.level == null
        }
        val top = if (onObi) MaterialTheme.gym.onObi else MaterialTheme.colorScheme.onBackground
        StatusIcons(top)
        Top(frame, step, top) { finish() }
        if (step == STEPS - 1) {
            Title(frame, "¿Kilos o libras?", if (s.weightUnit == WeightUnit.KG) MaterialTheme.gym.onObi else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun Top(frame: Frame, step: Int, color: Color, onSkip: () -> Unit) {
    Box(Modifier.offset(y = frame.top)) {
        Segments(step, STEPS, color)
        Row(
            Modifier.padding(start = 16.dp, top = 24.dp, end = 4.dp).fillMaxWidth().height(frame.touch),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${step + 1} de $STEPS", color = color, style = body(14, 20, bold = true))
            Box(
                Modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onSkip).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Saltar", color = color, style = body(15, 21, bold = true)) }
        }
    }
}

@Composable
private fun Title(frame: Frame, text: String, color: Color) {
    FitText(
        text, d3(), Modifier.offset(y = frame.top + 80.dp).padding(horizontal = 16.dp).height(92.dp),
        color = color, maxLines = 2,
    )
}

/** El título; sin respuesta elegida, sobre un bloque obi. */
@Composable
private fun Question(frame: Frame, text: String, unanswered: Boolean) {
    val gym = MaterialTheme.gym
    if (unanswered) {
        val height = if ('\n' in text) 196.dp else 152.dp
        Slab(0.dp, frame.top + height, gym.obi, BlockShape(bottomEnd = 30.dp))
    }
    Title(frame, text, if (unanswered) gym.onObi else MaterialTheme.colorScheme.onBackground)
}

/** Opciones como viñetas apiladas que llenan [height] guardando sus proporciones. */
@Composable
private fun Slabs(
    frame: Frame, options: List<Option>, weights: List<Int>, selected: Int?, top: Dp, height: Dp, onPick: (Int) -> Unit,
) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    // Cada viñeta se solapa 31 dp con la siguiente: el corte de 30 menos el surco.
    val overlap = 31.dp
    val scale = (height + overlap * (options.size - 1)) / weights.sum().dp
    var y = frame.top + top
    options.forEachIndexed { i, option ->
        val h = weights[i].dp * scale
        val last = i == options.lastIndex
        val active = i == selected
        val color = when {
            active -> gym.obi
            i % 2 == 1 -> colors.surfaceContainerHigh
            else -> colors.surfaceContainerLow
        }
        Slab(
            y, h, color, BlockShape(topStart = 30.dp, bottomEnd = if (last) 0.dp else 30.dp),
            Modifier.clickable(role = Role.RadioButton) { onPick(i) }.semantics { this.selected = active },
        ) {
            CompositionLocalProvider(LocalContentColor provides if (active) gym.onObi else colors.onSurface) {
                Column(
                    Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = if (last) 4.dp else 24.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    FitText(option.title, condensed(42, 42), Modifier.weight(1f, fill = false), maxLines = 1)
                    Text(
                        option.detail, color = if (active) gym.onObi else colors.onSurfaceVariant,
                        style = body(), maxLines = 2,
                    )
                }
            }
        }
        y += h - overlap
    }
}

@Composable
private fun Restore(frame: Frame, onBackup: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.offset(y = frame.top + frame.height - 84.dp).fillMaxWidth().height(84.dp).padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text("¿Ya tienes tus entrenos en otro sitio?", color = colors.onSurfaceVariant, style = small())
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            listOf("Restaurar una copia", "Importar de GymUp").forEach { label ->
                Box(
                    Modifier.heightIn(min = frame.touch).clickable(role = Role.Button, onClick = onBackup),
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = colors.onBackground, style = body(bold = true)) }
            }
        }
    }
}

@Composable
private fun Days(frame: Frame, selected: Int?, onPick: (Int) -> Unit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.offset(y = frame.top + 200.dp).fillMaxWidth().height(frame.height - 200.dp - 92.dp)) {
        // La más alta mide 418 en la maqueta.
        val scale = (maxHeight / 418.dp).coerceAtMost(1.2f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            (1..7).forEach { n ->
                val active = n == selected
                val color = when {
                    active -> gym.obi
                    n % 2 == 1 -> colors.surfaceContainerLow
                    else -> colors.surfaceContainerHigh
                }
                Box(
                    Modifier.weight(1f).height((96 + n * 46).dp * scale).clip(BlockShape(topStart = 10.dp))
                        .background(color)
                        .clickable(role = Role.RadioButton) { onPick(n) }
                        .semantics {
                            this.selected = active
                            contentDescription = if (n == 1) "1 día" else "$n días"
                        },
                ) {
                    Display(
                        "$n", condensed(if (active) 56 else 40, 48), Modifier.fillMaxWidth().padding(top = 24.dp),
                        color = if (active) gym.onObi else colors.onSurface, align = TextAlign.Center,
                    )
                }
            }
        }
    }
    Text(
        "Los que quieras hacer, aunque algunas semanas salgan menos.",
        Modifier.offset(y = frame.top + frame.height - 70.dp).padding(horizontal = 16.dp),
        color = colors.onBackground, style = body(),
    )
}

@Composable
private fun Units(frame: Frame, current: WeightUnit, hasWorkouts: Boolean, onPick: (WeightUnit) -> Unit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val kg = current == WeightUnit.KG
    val first = frame.top + 425.dp + frame.extra / 2
    val second = frame.top + 320.dp + frame.extra / 2

    @Composable
    fun Half(unit: WeightUnit, top: Dp, height: Dp, active: Boolean, shape: androidx.compose.ui.graphics.Shape, content: @Composable androidx.compose.foundation.layout.BoxScope.(Color) -> Unit) {
        Slab(
            top, height, if (active) gym.obi else colors.surfaceContainerHigh, shape,
            Modifier.clickable(role = Role.RadioButton) { onPick(unit) }.semantics {
                selected = active
                contentDescription = if (unit == WeightUnit.KG) "Kilos" else "Libras"
            },
        ) { content(if (active) gym.onObi else colors.onSurface) }
    }
    val note: @Composable (Color, Modifier) -> Unit = { color, modifier ->
        if (hasWorkouts) Text("Es la que usas ahora", modifier, color = color, style = body(bold = true))
    }
    Half(WeightUnit.KG, 0.dp, first, kg, BlockShape(bottomEnd = 110.dp)) { color ->
        if (kg) note(color, Modifier.padding(start = 16.dp, top = frame.top + 128.dp))
        Display("kg", condensed(210, 170), Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 104.dp), color = color)
    }
    Half(WeightUnit.LB, second, frame.full - second, !kg, BlockShape(topStart = 110.dp)) { color ->
        Display("lb", condensed(210, 170), Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 120.dp), color = color)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 20.dp + frame.bottom)) {
            if (!kg) note(color, Modifier.padding(bottom = 8.dp))
            Text(
                "Puedes cambiar todas las respuestas en Ajustes.",
                color = if (kg) colors.onSurfaceVariant else color, style = small(),
            )
        }
    }
}
