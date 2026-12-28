package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.domain.Fmt
import dev.appgym.domain.WorkoutStatus
import dev.appgym.domain.planKey
import dev.appgym.ui.components.DatePickerSheet
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.TimePickerSheet
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.state
import dev.appgym.ui.library.InkBar
import dev.appgym.ui.nav.StartWorkoutRoute
import dev.appgym.ui.nav.WorkoutRoute
import dev.appgym.ui.theme.gym
import java.time.LocalDate
import kotlinx.coroutines.launch

private class StartVm(val app: App) : ViewModel() {
    val programs = app.db.programs().all().state(null)
    val active = app.db.workouts().active().state(null)
}

private val modes = listOf(
    WorkoutStatus.ACTIVE to "Ahora",
    WorkoutStatus.DONE to "Ya hecho",
    WorkoutStatus.PLANNED to "Planificar",
)

@Composable
fun StartWorkoutScreen(nav: NavController, route: StartWorkoutRoute) {
    val vm = appViewModel { StartVm(it) }
    val programs by vm.programs.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var date by rememberSaveable { mutableLongStateOf(route.dateMillis.takeIf { it > 0 } ?: System.currentTimeMillis()) }
    var mode by rememberSaveable {
        val day = Fmt.localDate(date)
        val today = LocalDate.now()
        mutableStateOf(if (day < today) WorkoutStatus.DONE else if (day > today) WorkoutStatus.PLANNED else WorkoutStatus.ACTIVE)
    }
    var dayId by rememberSaveable { mutableLongStateOf(route.dayId) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }

    val running = active?.workout?.takeIf { mode == WorkoutStatus.ACTIVE }

    Screen(
        "Nuevo entreno",
        onBack = { nav.popBackStack() },
        bottomBar = {
            InkBar(
                when {
                    running != null -> "Volver al entreno en curso"
                    mode == WorkoutStatus.ACTIVE -> "Empezar entreno"
                    mode == WorkoutStatus.DONE -> "Apuntar entreno"
                    else -> "Guardar en el calendario"
                },
                enabled = !busy,
            ) {
                if (running != null) {
                    nav.navigate(WorkoutRoute(running.id)) { popUpTo<StartWorkoutRoute> { inclusive = true } }
                    return@InkBar
                }
                busy = true
                scope.launch {
                    val at = if (mode == WorkoutStatus.ACTIVE) System.currentTimeMillis() else date
                    val id = vm.app.workouts.create(dayId.takeIf { it > 0 }, mode, at)
                    nav.navigate(WorkoutRoute(id)) { popUpTo<StartWorkoutRoute> { inclusive = true } }
                }
            }
        },
    ) { padding ->
        val loaded = programs ?: return@Screen Loading()
        // La rutina del día con el que se llega va primero, para que la selección se vea sin desplazarse.
        val list = remember(loaded) {
            loaded.filter { it.days.isNotEmpty() }.sortedByDescending { p -> p.days.any { it.day.id == route.dayId } }
        }
        LazyColumn(contentPadding = padding) {
            item { ModeTabs(mode) { mode = it } }
            if (mode != WorkoutStatus.ACTIVE) item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GhostButton(Fmt.day(date), { pickDate = true }, Modifier.weight(2f), small = true)
                    GhostButton(Fmt.time(date), { pickTime = true }, Modifier.weight(1f), small = true)
                }
            }
            if (running != null) item {
                Panel {
                    Text("Tienes un entreno en curso", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Termina «${running.name}» antes de empezar otro.",
                        Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(list, key = { it.program.id }) { program ->
                SectionTitle(program.program.name)
                program.days.forEach { day ->
                    val picked = dayId == day.day.id
                    val count = when (day.exercises.size) {
                        0 -> "Sin ejercicios"
                        1 -> "1 ejercicio"
                        else -> "${day.exercises.size} ejercicios"
                    }
                    val names = day.exercises.joinToString(", ") { it.exercise.name }
                    val detail = listOfNotNull(
                        "La siguiente".takeIf { day.day.id == route.dayId && route.dayId > 0 },
                        count,
                        names.takeIf { it.isNotEmpty() && day.day.id != route.dayId },
                    ).joinToString(" · ")
                    val lead = day.exercises.firstOrNull()
                    OptionRow(
                        title = day.day.name,
                        detail = detail,
                        selected = picked,
                        leading = lead?.let {
                            { ExerciseBadge(it.exercise, entry = planKey(it.plan.id), size = 52.dp, onObi = picked) }
                        },
                        trailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                    ) { dayId = day.day.id }
                }
            }
            item {
                SectionTitle("Sin rutina")
                OptionRow(
                    title = "Entreno libre",
                    detail = "Añades los ejercicios sobre la marcha",
                    selected = dayId == 0L,
                    leading = null,
                    trailingIcon = Icons.Outlined.Add,
                ) { dayId = 0 }
            }
        }
    }

    if (pickDate) DatePickerSheet(date, { pickDate = false }, allowFuture = mode == WorkoutStatus.PLANNED) { date = it }
    if (pickTime) TimePickerSheet(date, { pickTime = false }) { date = it }
}

/** Tres opciones a todo el ancho: la activa en tinta, el resto con filete. */
@Composable
private fun ModeTabs(current: WorkoutStatus, onPick: (WorkoutStatus) -> Unit) {
    val gym = MaterialTheme.gym
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        modes.forEach { (status, label) ->
            val on = current == status
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .then(if (on) Modifier.background(gym.ink) else Modifier.border(1.dp, line))
                    .clickable(role = Role.RadioButton) { onPick(status) }
                    .semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (on) gym.onInk else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Fila elegible: la marcada es la única zona de acento de la pantalla. */
@Composable
private fun OptionRow(
    title: String,
    detail: String,
    selected: Boolean,
    leading: (@Composable () -> Unit)?,
    trailingIcon: ImageVector,
    onClick: () -> Unit,
) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) gym.onObi else colors.onSurface
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (selected) gym.obi else Color.Transparent)
                .clickable(onClick = onClick)
                .semantics { this.selected = selected; role = Role.RadioButton }
                .then(if (selected) Modifier else Modifier.ruleBottom(colors.outlineVariant, Gutter))
                .heightIn(min = 72.dp)
                .padding(horizontal = Gutter, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) gym.onObi else colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(trailingIcon, null)
        }
    }
}
