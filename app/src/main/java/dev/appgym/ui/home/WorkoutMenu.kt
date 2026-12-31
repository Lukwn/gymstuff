package dev.appgym.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import dev.appgym.app
import dev.appgym.data.db.Workout
import dev.appgym.domain.WorkoutStatus
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.nav.WorkoutRoute
import dev.appgym.ui.workout.WorkoutDialog
import dev.appgym.ui.workout.WorkoutEditDialog
import dev.appgym.ui.workout.repeatNow
import dev.appgym.ui.workout.shareWorkout
import dev.appgym.ui.workout.startUnlessRunning
import kotlinx.coroutines.launch

/** El menú contextual de un entreno, con sus diálogos. Una vez por pantalla, fuera de la lista. */
@Composable
internal fun rememberWorkoutMenu(nav: NavController): (Workout) -> List<MenuItem> {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<Pair<Workout, WorkoutDialog>?>(null) }

    asking?.let { (workout, dialog) -> WorkoutEditDialog(app, dialog, workout, { asking = null }) }

    return { w ->
        buildList {
            fun ask(label: String, icon: ImageVector, dialog: WorkoutDialog) = add(MenuItem(label, icon) { asking = w to dialog })
            when (w.status) {
                WorkoutStatus.DONE -> {
                    add(MenuItem("Editar entreno", Icons.Outlined.Edit) { nav.navigate(WorkoutRoute(w.id)) })
                    add(MenuItem("Repetir ahora", Icons.Outlined.EventRepeat) {
                        scope.launch { app.repeatNow(w.id)?.let { nav.navigate(WorkoutRoute(it)) } }
                    })
                    add(MenuItem("Compartir", Icons.Outlined.Share) {
                        scope.launch {
                            app.db.workouts().get(w.id)?.let { context.shareWorkout(it, app.settings.state.value.weightUnit) }
                        }
                    })
                }
                WorkoutStatus.PLANNED -> add(MenuItem("Empezar", Icons.Outlined.PlayArrow) {
                    scope.launch { nav.navigate(WorkoutRoute(app.startUnlessRunning(w) ?: w.id)) }
                })
                WorkoutStatus.ACTIVE -> Unit
            }
            ask("Cambiar nombre", Icons.Outlined.Edit, WorkoutDialog.Rename)
            if (w.status != WorkoutStatus.ACTIVE) ask("Cambiar fecha", Icons.Outlined.Schedule, WorkoutDialog.Date)
            if (w.status == WorkoutStatus.PLANNED) ask("Cambiar hora", Icons.Outlined.Schedule, WorkoutDialog.Time)
            add(MenuItem("Eliminar entreno", Icons.Outlined.Delete, danger = true) { asking = w to WorkoutDialog.Delete })
        }
    }
}
