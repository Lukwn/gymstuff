package dev.appgym.ui.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.nav.ExerciseEditRoute
import dev.appgym.ui.nav.ExerciseRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.launch

@Composable
internal fun LibraryScreen(nav: NavController) {
    val vm = appViewModel { BrowserVm(it) }
    val exerciseMenu = rememberExerciseMenu(nav, vm.app)
    Screen(
        "Ejercicios",
        actions = {
            IconButton({ nav.createExercise("", vm.muscle) }) {
                Icon(Icons.Outlined.Add, "Nuevo ejercicio")
            }
        },
    ) { padding ->
        ExerciseBrowser(
            vm,
            padding,
            onClick = { nav.navigate(ExerciseRoute(it.id)) },
            onCreate = { nav.createExercise(it, vm.muscle) },
            trailing = { exercise -> FavoriteButton(exercise.isFavorite, exercise.name) { toggleFavorite(vm.app, exercise.id) } },
            bottomSpace = PaddingValues(bottom = 24.dp),
            menu = exerciseMenu,
        )
    }
}

/** El menú contextual de un ejercicio, con su confirmación. */
@Composable
private fun rememberExerciseMenu(nav: NavController, app: App): (Exercise) -> List<MenuItem> {
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Pair<Exercise, Int>?>(null) }

    deleting?.let { (exercise, uses) -> DeleteExerciseDialog(app, exercise, uses, { deleting = null }) }

    return { exercise ->
        buildList {
            add(MenuItem("Resultados", Icons.Outlined.Insights) { nav.navigate(ExerciseStatsRoute(exercise.id)) })
            add(MenuItem("Editar", Icons.Outlined.Edit) { nav.navigate(ExerciseEditRoute(exercise.id)) })
            add(MenuItem("Cambiar ilustración", Icons.Outlined.Image) { nav.navigate(IllustrationRoute(exercise.id)) })
            add(
                MenuItem(
                    if (exercise.isArchived) "Desarchivar" else "Archivar",
                    if (exercise.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                ) { toggleArchived(app, exercise.id) }
            )
            if (exercise.isCustom) add(MenuItem("Eliminar", Icons.Outlined.Delete, danger = true) {
                scope.launch { deleting = exercise to app.db.exercises().usage(exercise.id) }
            })
        }
    }
}

@Composable
internal fun FavoriteButton(favorite: Boolean, name: String, onToggle: () -> Unit) {
    IconToggleButton(favorite, { onToggle() }) {
        Icon(
            if (favorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
            if (favorite) "Quitar $name de favoritos" else "Marcar $name como favorito",
            tint = if (favorite) MaterialTheme.gym.ink else MaterialTheme.colorScheme.outline,
        )
    }
}

internal fun toggleArchived(app: App, id: Long) {
    app.scope.launch {
        val dao = app.db.exercises()
        dao.get(id)?.let { dao.update(it.copy(isArchived = !it.isArchived)) }
    }
}

internal fun toggleFavorite(app: App, id: Long) {
    app.scope.launch {
        val dao = app.db.exercises()
        dao.get(id)?.let { dao.update(it.copy(isFavorite = !it.isFavorite)) }
    }
}
