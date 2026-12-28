package dev.appgym.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavController
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.nav.ExercisePickerRoute
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.launch

@Composable
internal fun ExercisePickerScreen(nav: NavController, route: ExercisePickerRoute, result: SavedStateHandle) {
    val vm = appViewModel { BrowserVm(it) }
    /** En orden de selección, que es el orden en el que se añaden. */
    var selected by rememberSaveable { mutableStateOf(longArrayOf()) }
    var adding by remember { mutableStateOf(false) }

    val created by remember(result) { result.getStateFlow(CREATED_KEY, 0L) }.collectAsState()
    LaunchedEffect(created) {
        if (created != 0L) {
            if (created !in selected) selected += created
            result[CREATED_KEY] = 0L
        }
    }

    fun add() {
        adding = true
        val ids = selected.toList()
        val app = vm.app
        app.scope.launch {
            if (route.workoutId != 0L) app.workouts.addExercises(route.workoutId, ids)
            else ProgramRepo(app).addExercises(route.dayId, ids)
        }
        nav.popBackStack()
    }

    Screen(
        "Añadir ejercicios",
        onBack = { nav.popBackStack() },
        bottomBar = {
            InkBar(
                when (selected.size) {
                    0 -> "Añadir ejercicios"
                    1 -> "Añadir 1 ejercicio"
                    else -> "Añadir ${selected.size} ejercicios"
                },
                enabled = selected.isNotEmpty() && !adding,
                onClick = ::add,
            )
        },
    ) { padding ->
        ExerciseBrowser(
            vm,
            padding,
            onClick = { e -> selected = if (e.id in selected) selected.filter { it != e.id }.toLongArray() else selected + e.id },
            onCreate = { nav.createExercise(it, vm.muscle) },
            trailing = { exercise -> OrderBadge(selected.indexOf(exercise.id) + 1) },
            isSelected = { it.id in selected },
        )
    }
}

/** Puesto en la selección; 0 = sin elegir. */
@Composable
private fun OrderBadge(order: Int) {
    val gym = MaterialTheme.gym
    Box(
        Modifier.size(28.dp)
            .then(if (order > 0) Modifier.background(gym.obi) else Modifier.border(1.dp, MaterialTheme.colorScheme.outline))
            .semantics { if (order > 0) contentDescription = "Seleccionado, número $order" },
        Alignment.Center,
    ) {
        if (order > 0) Text("$order", style = MaterialTheme.typography.labelLarge, color = gym.onObi)
    }
}
