package dev.appgym.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import dev.appgym.App
import dev.appgym.app
import dev.appgym.data.db.DayFull
import dev.appgym.data.db.Workout
import dev.appgym.domain.DoneRef
import dev.appgym.domain.Fmt
import dev.appgym.domain.Muscle
import dev.appgym.domain.Period
import dev.appgym.domain.PlanRef
import dev.appgym.domain.Totals
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.bySeries
import dev.appgym.domain.isWork
import dev.appgym.domain.muscleSets
import dev.appgym.domain.suggestedDay
import dev.appgym.domain.totals
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.LocalRailInset
import dev.appgym.ui.components.MuscleMap
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Seam
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.health.HealthStrip
import dev.appgym.ui.health.hasData
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.HealthRoute
import dev.appgym.ui.nav.ProgramsRoute
import dev.appgym.ui.nav.StartWorkoutRoute
import dev.appgym.ui.nav.HomeRoute
import dev.appgym.ui.nav.StatisticsRoute
import dev.appgym.ui.nav.SurveyRoute
import dev.appgym.ui.nav.WeekRoute
import dev.appgym.ui.nav.WorkoutRoute
import dev.appgym.ui.theme.SlantBottomShape
import dev.appgym.ui.theme.SlantLeftShape
import dev.appgym.ui.theme.SlantParallelogramShape
import dev.appgym.ui.theme.SlantRightShape
import dev.appgym.ui.theme.SlantTopShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.overlapSlantStart
import dev.appgym.ui.theme.overlapSlantTop
import dev.appgym.ui.week.WeekBanner
import dev.appgym.ui.workout.rememberNow
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

private class Suggestion(val program: String, val day: DayFull)

private class HomeData(
    val active: Workout?,
    val suggestion: Suggestion?,
    val days: Map<LocalDate, List<WorkoutItem>>,
    val unit: WeightUnit,
    val firstDay: Int,
)

private class PeriodData(
    val period: Period,
    val now: Totals,
    val before: Totals?,
    val muscles: Map<Muscle, Double>,
)

private class HomeVm(private val app: App) : ViewModel() {
    val period = MutableStateFlow(Period.WEEK)
    val health = app.health.glance

    fun refreshHealth() {
        viewModelScope.launch { app.health.refreshGlance() }
    }

    /** Entrenos y series, leídos una sola vez para la pantalla entera. */
    private val log = combine(app.db.workouts().headers(), app.db.workouts().setRows()) { headers, rows ->
        workoutItems(headers, rows) to rows
    }.flowOn(Dispatchers.Default).shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    /** Si toca la encuesta; null mientras se decide. */
    val needsSurvey = flow {
        emit(!app.week.surveyDone.value && app.settings.get().goal == null && app.db.workouts().activeId() == null)
    }.state(null)

    /** El resumen de la última semana completa mientras no se haya abierto ni quitado. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val lastWeek = combine(app.week.seen, app.settings.flow) { seen, settings ->
        app.week.lastWeekStart(LocalDate.now(), settings.firstDayOfWeek).takeIf { it != seen }
    }.distinctUntilChanged().flatMapLatest { start ->
        if (start == null) flowOf(null) else app.week.summary(start)
    }.state(null)

    val state = combine(log, app.db.programs().all(), app.settings.state) { (items, _), programs, settings ->
        val done = items.filter { it.workout.status == WorkoutStatus.DONE }
        val dayId = suggestedDay(
            programs.map { p -> PlanRef(p.program.id, p.days.map { it.day.id }) },
            done.map { DoneRef(it.workout.programId, it.workout.dayId) },
        )
        HomeData(
            active = items.firstOrNull { it.workout.status == WorkoutStatus.ACTIVE }?.workout,
            suggestion = programs.firstNotNullOfOrNull { p ->
                p.days.firstOrNull { it.day.id == dayId }?.let { Suggestion(p.program.name, it) }
            },
            days = items.groupBy { it.session.date },
            unit = settings.weightUnit,
            firstDay = settings.firstDayOfWeek,
        )
    }.flowOn(Dispatchers.Default).state(null)

    val summary = combine(log, period) { (items, rows), period ->
        val today = LocalDate.now()
        val range = period.range(today)
        val previous = period.previous(today)
        val sessions = items.doneSessions
        val ids = sessions.filter { range == null || it.date in range }.mapTo(HashSet()) { it.id }
        PeriodData(
            period = period,
            now = totals(sessions.filter { it.id in ids }),
            before = previous?.let { r -> totals(sessions.filter { it.date in r }) },
            muscles = muscleSets(rows.filter { it.isWork && it.workoutId in ids }.bySeries().map { it.first().muscle to it.first().secondary }),
        )
    }.flowOn(Dispatchers.Default).state(null)
}

@Composable
internal fun HomeScreen(nav: NavController) {
    val vm = appViewModel { HomeVm(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val lastWeek by vm.lastWeek.collectAsStateWithLifecycle()
    val needsSurvey by vm.needsSurvey.collectAsStateWithLifecycle()
    val health by vm.health.collectAsStateWithLifecycle()
    LifecycleResumeEffect(vm) {
        vm.refreshHealth()
        onPauseOrDispose {}
    }
    val week = LocalContext.current.app.week
    val surveyDone by week.surveyDone.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var selected by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }

    if (!surveyDone && needsSurvey != false) {
        LaunchedEffect(needsSurvey) {
            // Solo desde Inicio: un aviso pulsado manda antes que la encuesta.
            if (needsSurvey == true && nav.currentBackStackEntry?.destination?.hasRoute(HomeRoute::class) == true) {
                nav.navigate(SurveyRoute) { launchSingleTop = true }
            }
        }
        return Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
    }
    val data = state ?: return Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { Loading() }
    val date = LocalDate.ofEpochDay(selected)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(Seam),
        ) {
            item { HeroPoster(data) }
            lastWeek?.takeIf { data.active == null }?.let { s ->
                item { WeekBanner(s, { nav.navigate(WeekRoute(s.start.toEpochDay())) }) { week.markSeen(s.start) } }
            }
            item {
                WeekStrip(date, data.firstDay, data.days) {
                    selected = it.toEpochDay()
                    month = YearMonth.from(it).toString()
                }
            }
            health?.takeIf { it.hasData }?.let { glance ->
                item { HealthStrip(glance, data.unit) { nav.navigate(HealthRoute) } }
            }
            summary?.let { s ->
                item { SectionTitle("Resumen", action = "Estadísticas") { nav.navigate(StatisticsRoute) } }
                item { ChipRow(Period.entries, { it == s.period }, { it.label }, { vm.period.value = it }) }
                item { SummaryPanel(s, data.unit) }
                item { MusclePanel(s.muscles) }
            }
            item {
                Calendar(
                    YearMonth.parse(month), date, data.firstDay, data.days,
                    onMonth = {
                        month = it.toString()
                        val today = LocalDate.now()
                        selected = (if (YearMonth.from(today) == it) today else it.atDay(1)).toEpochDay()
                    },
                    onDay = { selected = it.toEpochDay() },
                )
            }
            item { SelectedDayBar(nav, date) }
            items(data.days[date].orEmpty(), key = { it.workout.id }) { WorkoutRow(nav, it, data.unit) }
        }
        HomeActionDock(nav, data)
    }
}

/** Portada a sangre en color obi con corte diagonal y lista de ejercicios debajo. */
@Composable
private fun HeroPoster(data: HomeData) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val rail = LocalRailInset.current
    val active = data.active
    val suggestion = data.suggestion

    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(SlantBottomShape())
                .background(gym.obi)
                .statusBarsPadding()
                .padding(start = Gutter, end = Gutter, top = 16.dp, bottom = 52.dp),
        ) {
            when {
                active != null -> {
                    val now by rememberNow(1000)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Entreno en curso", style = MaterialTheme.typography.labelLarge, color = gym.onObi)
                        Text(
                            active.name,
                            style = MaterialTheme.typography.displayMedium,
                            color = gym.onObi,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(Fmt.clock((now - active.startedAt) / 1000), style = MaterialTheme.typography.displayLarge, color = gym.onObi)
                    }
                }
                suggestion != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Siguiente · ${suggestion.program}",
                            style = MaterialTheme.typography.labelLarge,
                            color = gym.onObi,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            suggestion.day.day.name,
                            style = MaterialTheme.typography.displayLarge,
                            color = gym.onObi,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Prepara tu rutina", style = MaterialTheme.typography.displayMedium, color = gym.onObi)
                        Text(
                            "Crea una rutina o elige una plantilla y aquí verás qué toca cada día.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = gym.onObi,
                        )
                    }
                }
            }
        }
        if (active == null && suggestion != null) {
            val exercises = suggestion.day.exercises
            Column(
                Modifier
                    .fillMaxWidth()
                    .overlapSlantTop(Seam)
                    .clip(SlantTopShape())
                    .background(colors.surfaceContainerLow)
                    .padding(start = Gutter, end = Gutter + rail, top = 44.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (exercises.isEmpty()) {
                    Text(
                        "Este día aún no tiene ejercicios",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    exercises.take(6).forEach { plan ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                plan.exercise.name,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (plan.plan.target.isNotBlank()) {
                                Text(
                                    plan.plan.target,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    if (exercises.size > 6) {
                        Text(
                            "y ${exercises.size - 6} más",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Barra inferior fija de Inicio: acción principal + icono diagonal para elegir otro entreno. */
@Composable
private fun HomeActionDock(nav: NavController, data: HomeData) {
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val active = data.active
    val suggestion = data.suggestion

    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.background)
            .navigationBarsPadding()
            .padding(top = Seam)
            .height(61.dp),
    ) {
        when {
            active != null -> {
                DockPrimary("Continuar", Modifier.fillMaxSize()) { nav.navigate(WorkoutRoute(active.id)) }
            }
            suggestion != null -> {
                DockPrimary(
                    "Empezar",
                    Modifier.weight(1f).fillMaxHeight().clip(SlantRightShape()),
                ) { nav.navigate(StartWorkoutRoute(suggestion.day.day.id)) }
                Box(
                    Modifier
                        .width(84.dp)
                        .fillMaxHeight()
                        .overlapSlantStart(10.dp)
                        .clip(SlantLeftShape())
                        .background(colors.surfaceContainerHigh)
                        .clickable(role = Role.Button) { nav.navigate(StartWorkoutRoute()) }
                        .padding(start = 10.dp)
                        .semantics { contentDescription = "Otro entreno" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(24.dp), tint = colors.onSurface)
                }
            }
            else -> {
                DockPrimary(
                    "Ver rutinas",
                    Modifier.weight(1f).fillMaxHeight().clip(SlantRightShape()),
                ) {
                    nav.navigate(ProgramsRoute) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                Box(
                    Modifier
                        .width(84.dp)
                        .fillMaxHeight()
                        .overlapSlantStart(10.dp)
                        .clip(SlantLeftShape())
                        .background(colors.surfaceContainerHigh)
                        .clickable(role = Role.Button) { nav.navigate(StartWorkoutRoute()) }
                        .padding(start = 10.dp)
                        .semantics { contentDescription = "Entreno libre" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(24.dp), tint = colors.onSurface)
                }
            }
        }
    }
}

@Composable
private fun DockPrimary(text: String, modifier: Modifier, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    Row(
        modifier
            .background(gym.ink)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(end = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.PlayArrow, null, Modifier.size(22.dp), tint = gym.onInk)
        Text(text, style = MaterialTheme.typography.headlineMedium, color = gym.onInk)
    }
}

@Composable
private fun SelectedDayBar(nav: NavController, date: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val rail = LocalRailInset.current
    val today = LocalDate.now()
    val addLabel = when {
        date < today -> "Apuntar entreno"
        date > today -> "Planificar entreno"
        else -> "Añadir entreno"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerLow)
            .padding(start = Gutter, end = Gutter + rail, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            Fmt.date(Fmt.startOfDay(date), "EEE d MMM").replaceFirstChar { it.uppercase(Fmt.locale) },
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurfaceVariant,
        )
        Box(
            Modifier
                .size(width = 54.dp, height = 48.dp)
                .clip(SlantParallelogramShape(0.18f))
                .background(gym.obi)
                .clickable(role = Role.Button) {
                    val at = date.atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    nav.navigate(StartWorkoutRoute(dateMillis = at))
                }
                .semantics { contentDescription = addLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Add, null, Modifier.size(22.dp), tint = gym.onObi)
        }
    }
}

@Composable
private fun SummaryPanel(data: PeriodData, unit: WeightUnit) {
    val now = data.now
    val before = data.before
    val colors = MaterialTheme.colorScheme
    Panel {
        Row(Modifier.fillMaxWidth()) {
            Compared("${now.workouts}", "Entrenos", before?.let { "${it.workouts}" }, Modifier.weight(1f))
            Compared("${now.sets}", "Series", before?.let { "${it.sets}" }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            Compared(Fmt.volume(now.volumeKg, unit), "Volumen", before?.let { Fmt.volume(it.volumeKg, unit) }, Modifier.weight(1f))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Schedule, "Tiempo", Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                    Text(Fmt.duration(now.durationSec), style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                }
                if (before != null) Text(
                    "Antes ${Fmt.duration(before.durationSec)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (before != null) Text(
            "Antes: el tramo anterior de la misma duración",
            Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun Compared(value: String, label: String, before: String?, modifier: Modifier) {
    Column(modifier) {
        Stat(value, label)
        if (before != null) Text("Antes $before", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MusclePanel(sets: Map<Muscle, Double>) {
    val max = sets.values.maxOrNull()
    Panel {
        MuscleMap(sets.mapValues { (it.value / (max ?: 1.0)).toFloat() }, Modifier.padding(horizontal = 16.dp))
        if (max == null) Text(
            "Sin series en este periodo. Registra un entreno para ver qué músculos trabajas.",
            Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        ) else Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(Gutter)) {
            sets.entries.sortedByDescending { it.value }.take(3).forEach { (muscle, n) ->
                Stat(Fmt.num(n, 1), muscle.label, Modifier.weight(1f))
            }
        }
    }
}
