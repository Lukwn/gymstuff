package dev.appgym.ui.home

import androidx.compose.foundation.clickable
import dev.appgym.ui.components.BigFigure
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.PlanExerciseFull
import dev.appgym.data.db.Workout
import dev.appgym.data.db.WorkoutExerciseFull
import dev.appgym.domain.Calc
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
import dev.appgym.domain.planKey
import dev.appgym.domain.seriesCount
import dev.appgym.domain.suggestedDay
import dev.appgym.domain.totals
import dev.appgym.domain.workoutKey
import dev.appgym.ui.components.CartelPoster
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.PosterArt
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.SquareIconButton
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.heaviestWeight
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.photo
import dev.appgym.ui.components.state
import dev.appgym.ui.figure.FigureEngine
import dev.appgym.ui.figure.MuscleBars
import dev.appgym.ui.figure.MuscleZone
import dev.appgym.ui.health.HealthStrip
import dev.appgym.ui.health.hasData
import dev.appgym.ui.nav.DayRoute
import dev.appgym.ui.nav.HealthRoute
import dev.appgym.ui.nav.HomeRoute
import dev.appgym.ui.nav.ProgramsRoute
import dev.appgym.ui.nav.StartWorkoutRoute
import dev.appgym.ui.nav.StatisticsRoute
import dev.appgym.ui.nav.SurveyRoute
import dev.appgym.ui.nav.WeekRoute
import dev.appgym.ui.nav.WorkoutRoute
import dev.appgym.ui.week.WeekBanner
import dev.appgym.ui.workout.rememberNow
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt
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
    /** Los ejercicios del entreno en curso, para la portada. */
    val activeRows: List<WorkoutExerciseFull>,
    val suggestion: Suggestion?,
    val days: Map<LocalDate, List<WorkoutItem>>,
    val unit: WeightUnit,
    val firstDay: Int,
    val restSec: Int,
    val restSidesSec: Int,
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

    val state = combine(log, app.db.programs().all(), app.db.workouts().active(), app.settings.state) { (items, _), programs, active, settings ->
        val done = items.filter { it.workout.status == WorkoutStatus.DONE }
        val dayId = suggestedDay(
            programs.map { p -> PlanRef(p.program.id, p.days.map { it.day.id }) },
            done.map { DoneRef(it.workout.programId, it.workout.dayId) },
        )
        HomeData(
            active = items.firstOrNull { it.workout.status == WorkoutStatus.ACTIVE }?.workout,
            activeRows = active?.exercises.orEmpty(),
            suggestion = programs.firstNotNullOfOrNull { p ->
                p.days.firstOrNull { it.day.id == dayId }?.let { Suggestion(p.program.name, it) }
            },
            days = items.groupBy { it.session.date },
            unit = settings.weightUnit,
            firstDay = settings.firstDayOfWeek,
            restSec = settings.restWorkSec,
            restSidesSec = settings.restSidesSec,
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
    val context = LocalContext.current
    val week = context.app.week
    val surveyDone by week.surveyDone.collectAsStateWithLifecycle()
    var month by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var selected by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val workoutMenu = rememberWorkoutMenu(nav)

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

    LaunchedEffect(Unit) { FigureEngine.warm(context.app) }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Today(nav, data) }
            lastWeek?.takeIf { data.active == null }?.let { s ->
                item { WeekBanner(s, { nav.navigate(WeekRoute(s.start.toEpochDay())) }) { week.markSeen(s.start) } }
            }
            health?.takeIf { it.hasData }?.let { glance ->
                item { HealthStrip(glance, data.unit) { nav.navigate(HealthRoute) } }
            }
            summary?.let { s ->
                item { SectionTitle("Resumen", action = "Estadísticas") { nav.navigate(StatisticsRoute) } }
                item { ChipRow(Period.entries, { it == s.period }, { it.label }, { vm.period.value = it }, Modifier.padding(bottom = 8.dp)) }
                item { SummaryPanel(s, data.unit) }
                item { SectionTitle("Músculos") }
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
            items(data.days[date].orEmpty(), key = { it.workout.id }) { WorkoutRow(nav, it, data.unit, workoutMenu) }
        }
        Box(
            Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.background)
        )
    }
}

/** Qué toca hoy: el dibujo, el título, lo que lo acompaña y los botones. */
@Composable
private fun Today(nav: NavController, data: HomeData) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val active = data.active
    val suggestion = data.suggestion
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }

    Column(Modifier.fillMaxWidth()) {
        when {
            active != null -> {
                // Primero lo que queda por hacer; con todo hecho, cualquiera sirve de portada.
                val entries = data.activeRows.sortedBy { it.isDone }
                    .map { CoverEntry(it.exercise, workoutKey(it.entry.id), it.sets.mapNotNull { s -> s.weightKg }.maxOrNull()) }
                CartelPoster(active.name, posterArt(entries), top = top)
            }
            suggestion != null -> CartelPoster(
                suggestion.day.day.name,
                posterArt(suggestion.day.exercises.map { CoverEntry(it.exercise, planKey(it.plan.id), null) }),
                Modifier.clickable(onClickLabel = "Ver el día") { nav.navigate(DayRoute(suggestion.day.day.id)) },
                top = top,
            )
            else -> CartelPoster("Prepara tu rutina", null, top = top)
        }
        Column(Modifier.padding(start = Gutter, end = Gutter, top = 16.dp)) {
            when {
                active != null -> {
                    val now by rememberNow(1000)
                    Text("Entreno en curso", style = type.titleSmall)
                    Text(
                        Fmt.clock((now - active.startedAt) / 1000),
                        Modifier.padding(top = 4.dp),
                        style = type.displaySmall.copy(fontFeatureSettings = "tnum"),
                    )
                }
                suggestion != null -> {
                    Text(
                        "Siguiente · ${suggestion.program}",
                        style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(dayDetail(suggestion.day.exercises, data.restSec, data.restSidesSec), style = type.bodySmall, color = colors.onSurfaceVariant)
                }
                else -> Text(
                    "Crea una rutina o elige una plantilla y aquí verás qué toca cada día.",
                    style = type.bodyMedium, color = colors.onSurfaceVariant,
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 12.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                active != null -> InkButton("Seguir", { nav.navigate(WorkoutRoute(active.id)) }, Modifier.weight(1f))
                suggestion != null -> {
                    InkButton("Empezar", { nav.navigate(StartWorkoutRoute(suggestion.day.day.id)) }, Modifier.weight(1f))
                    GhostButton(
                        "Otro", { nav.navigate(StartWorkoutRoute()) },
                        Modifier.width(100.dp).semantics { contentDescription = "Otro entreno" },
                    )
                }
                else -> {
                    InkButton("Ver rutinas", {
                        nav.navigate(ProgramsRoute) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }, Modifier.weight(1f))
                    GhostButton(
                        "Libre", { nav.navigate(StartWorkoutRoute()) },
                        Modifier.width(100.dp).semantics { contentDescription = "Entreno libre" },
                    )
                }
            }
        }
        Rule()
    }
}

/** Lo que se tarda en hacer una serie, sin contar el descanso. */
private const val SET_SECONDS = 40

/** Ejercicios, series y lo que se viene a tardar, a cinco minutos. */
private fun dayDetail(exercises: List<PlanExerciseFull>, restSec: Int, sidesSec: Int): String {
    if (exercises.isEmpty()) return "Este día aún no tiene ejercicios"
    val sets = exercises.associateWith { Calc.targetSets(it.plan.target) ?: 3 }
    val seconds = sets.entries.sumOf { (e, n) ->
        val work = if (e.exercise.unilateral) 2 * SET_SECONDS + (e.plan.rests.sides ?: sidesSec) else SET_SECONDS
        n * (work + (e.plan.rests.work ?: restSec))
    }
    val total = sets.values.sum()
    return listOf(
        if (exercises.size == 1) "1 ejercicio" else "${exercises.size} ejercicios",
        if (total == 1) "1 serie" else "$total series",
        "unos ${((seconds / 300.0).roundToInt() * 5).coerceAtLeast(5)} min",
    ).joinToString(" · ")
}

private val WorkoutExerciseFull.isDone: Boolean
    get() = entry.finishedAt != null || Calc.targetSets(entry.target)?.let { sets.seriesCount() >= it } == true

/** Un ejercicio que puede ilustrar la portada. [weightKg]: el de los discos; sin él, el de la serie más pesada. */
private class CoverEntry(val exercise: Exercise, val key: String, val weightKg: Double?)

/** El primer ejercicio con dibujo; si ninguno tiene, el primero con foto. */
@Composable
private fun posterArt(entries: List<CoverEntry>): PosterArt? {
    val art = illustrations()
    val drawn = entries.firstNotNullOfOrNull { e ->
        if (art.photo(e.exercise, e.key) != null) null
        else art.resolve(e.exercise.id, e.exercise.catalogKey, e.key)?.let { e to it }
    }
    if (drawn == null) return entries.firstNotNullOfOrNull { art.photo(it.exercise, it.key) }?.let { PosterArt(photo = it) }
    val (entry, id) = drawn
    return PosterArt(id, weightKg = entry.weightKg ?: heaviestWeight(entry.exercise.id), barKg = entry.exercise.barKg)
}

@Composable
private fun SelectedDayBar(nav: NavController, date: LocalDate) {
    val today = LocalDate.now()
    val addLabel = when {
        date < today -> "Apuntar entreno"
        date > today -> "Planificar entreno"
        else -> "Añadir entreno"
    }
    SectionTitle(
        Fmt.date(Fmt.startOfDay(date), "EEE d MMM").replaceFirstChar { it.uppercase(Fmt.locale) },
        trailing = {
            SquareIconButton(Icons.Outlined.Add, addLabel, {
                val at = date.atTime(LocalTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                nav.navigate(StartWorkoutRoute(dateMillis = at))
            })
        },
    )
}

/** Cuatro cifras en cuadrícula, separadas por filetes. */
@Composable
private fun SummaryPanel(data: PeriodData, unit: WeightUnit) {
    val now = data.now
    val before = data.before
    Column {
        Rule()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Compared("${now.workouts}", "Entrenos", before?.let { "${it.workouts}" }, Modifier.weight(1f))
            VerticalRule()
            Compared("${now.sets}", "Series", before?.let { "${it.sets}" }, Modifier.weight(1f))
        }
        Rule()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Compared(Fmt.volume(now.volumeKg, unit), "Volumen", before?.let { Fmt.volume(it.volumeKg, unit) }, Modifier.weight(1f))
            VerticalRule()
            Compared(Fmt.duration(now.durationSec), "Tiempo", before?.let { Fmt.duration(it.durationSec) }, Modifier.weight(1f))
        }
        Rule()
        if (before != null) Text(
            "Antes: el tramo anterior de la misma duración",
            Modifier.padding(horizontal = Gutter, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun VerticalRule() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
}

@Composable
private fun Compared(value: String, label: String, before: String?, modifier: Modifier) {
    Column(modifier.padding(horizontal = Gutter, vertical = 12.dp).semantics(mergeDescendants = true) {}) {
        BigFigure(value)
        Text(
            if (before == null) label else "$label · antes $before",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** La figura del periodo y los músculos con más series. */
@Composable
private fun MusclePanel(sets: Map<Muscle, Double>) {
    if (sets.values.none { it > 0 }) return Text(
        "Sin series en este periodo. Registra un entreno para ver qué músculos trabajas.",
        Modifier.padding(horizontal = Gutter),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column {
        MuscleZone(sets)
        MuscleBars(sets, Modifier.padding(top = 4.dp), limit = 5)
    }
}
