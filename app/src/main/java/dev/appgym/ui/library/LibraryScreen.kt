package dev.appgym.ui.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.nav.ExerciseRoute
import kotlinx.coroutines.launch

@Composable
internal fun LibraryScreen(nav: NavController) {
    val vm = appViewModel { BrowserVm(it) }
    Screen(
        "Ejercicios",
        fab = {
            ExtendedFloatingActionButton(
                text = { Text("Nuevo ejercicio") },
                icon = { Icon(Icons.Outlined.Add, "Nuevo ejercicio") },
                onClick = { nav.createExercise("") },
            )
        },
    ) { padding ->
        ExerciseBrowser(
            vm,
            padding,
            onClick = { nav.navigate(ExerciseRoute(it.id)) },
            onCreate = { nav.createExercise(it) },
            trailing = { exercise -> FavoriteButton(exercise.isFavorite, exercise.name) { toggleFavorite(vm.app, exercise.id) } },
            bottomSpace = PaddingValues(bottom = 88.dp),
        )
    }
}

@Composable
internal fun FavoriteButton(favorite: Boolean, name: String, onToggle: () -> Unit) {
    IconToggleButton(favorite, { onToggle() }) {
        Icon(
            if (favorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
            if (favorite) "Quitar $name de favoritos" else "Marcar $name como favorito",
            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        )
    }
}

internal fun toggleFavorite(app: App, id: Long) {
    app.scope.launch {
        val dao = app.db.exercises()
        dao.get(id)?.let { dao.update(it.copy(isFavorite = !it.isFavorite)) }
    }
}
