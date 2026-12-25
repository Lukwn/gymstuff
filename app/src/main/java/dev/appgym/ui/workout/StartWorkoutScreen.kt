package dev.appgym.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.domain.Fmt
import dev.appgym.domain.WorkoutStatus
import dev.appgym.ui.components.DatePickerSheet
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.TimePickerSheet
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.StartWorkoutRoute
import dev.appgym.ui.nav.WorkoutRoute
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
            Button(
                onClick = {
                    if (running != null) {
                        nav.navigate(WorkoutRoute(running.id)) { popUpTo<StartWorkoutRoute> { inclusive = true } }
                        return@Button
                    }
                    busy = true
                    scope.launch {
                        val at = if (mode == WorkoutStatus.ACTIVE) System.currentTimeMillis() else date
                        val id = vm.app.workouts.create(dayId.takeIf { it > 0 }, mode, at)
                        nav.navigate(WorkoutRoute(id)) { popUpTo<StartWorkoutRoute> { inclusive = true } }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(Gutter),
            ) {
                Text(
                    when {
                        running != null -> "Volver al entreno en curso"
                        mode == WorkoutStatus.ACTIVE -> "Empezar entreno"
                        mode == WorkoutStatus.DONE -> "Apuntar entreno"
                        else -> "Guardar en el calendario"
                    }
                )
            }
        },
    ) { padding ->
        val loaded = programs ?: return@Screen Loading()
        // La rutina del día con el que se llega va primero, para que la selección se vea sin desplazarse.
        val list = remember(loaded) {
            loaded.filter { it.days.isNotEmpty() }.sortedByDescending { p -> p.days.any { it.day.id == route.dayId } }
        }
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp)) {
                    modes.forEachIndexed { i, (value, label) ->
                        SegmentedButton(mode == value, { mode = value }, SegmentedButtonDefaults.itemShape(i, modes.size)) { Text(label) }
                    }
                }
            }
            if (mode != WorkoutStatus.ACTIVE) item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pickDate = true }, Modifier.weight(2f)) { Text(Fmt.day(date)) }
                    OutlinedButton({ pickTime = true }, Modifier.weight(1f)) { Text(Fmt.time(date)) }
                }
            }
            if (running != null) item {
                Panel(color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Text("Tienes un entreno en curso", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Termina «${running.name}» antes de empezar otro.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            item {
                Panel(padding = noPadding) {
                    Option("Entreno libre", "Añades los ejercicios sobre la marcha", dayId == 0L) { dayId = 0 }
                }
            }
            items(list, key = { it.program.id }) { program ->
                SectionTitle(program.program.name)
                Panel(padding = noPadding) {
                    program.days.forEach { day ->
                        val names = day.exercises.joinToString(", ") { it.exercise.name }
                        Option(day.day.name, names.ifEmpty { "Sin ejercicios" }, dayId == day.day.id) { dayId = day.day.id }
                    }
                }
            }
        }
    }

    if (pickDate) DatePickerSheet(date, { pickDate = false }, allowFuture = mode == WorkoutStatus.PLANNED) { date = it }
    if (pickTime) TimePickerSheet(date, { pickTime = false }) { date = it }
}

@Composable
private fun Option(title: String, detail: String, selected: Boolean, onClick: () -> Unit) =
    ListRow(title, detail = detail, trailing = { RadioButton(selected, null) }, onClick = onClick)
