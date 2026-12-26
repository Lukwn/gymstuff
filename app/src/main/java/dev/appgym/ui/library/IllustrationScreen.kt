package dev.appgym.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.domain.IllustrationItem
import dev.appgym.domain.Illustrations
import dev.appgym.domain.exerciseKey
import dev.appgym.ui.components.ExerciseBadge
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Illustration
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MuscleBadge
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Seam
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.describe
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.launch

private class IllustrationVm(val app: App, exerciseId: Long) : ViewModel() {
    val exercise = app.db.exercises().observe(exerciseId).state(null)
}

/** Cambia la ilustración del ejercicio, de una fila de un día o de una de un entreno, según la clave de la ruta. */
@Composable
internal fun IllustrationScreen(nav: NavController, route: IllustrationRoute) {
    val vm = appViewModel { IllustrationVm(it, route.exerciseId) }
    val loaded by vm.exercise.collectAsStateWithLifecycle()
    val art = illustrations()
    val title = "Elegir ilustración"
    val exercise = loaded
    if (exercise == null || art.groups.isEmpty()) return Screen(title, onBack = { nav.popBackStack() }) { Loading() }

    val key = route.key
    val own = art.picked(key)
    /** Lo que se vería sin elegir nada aquí. */
    val automatic = remember(art) { art.copy(picks = art.picks - key) }
    // Solo al abrir: si cambiara con la elección, la cuadrícula se reordenaría mientras se cierra la pantalla.
    val groups = remember(art.groups) {
        val shown = art.resolve(exercise.id, exercise.catalogKey, key) ?: automatic.resolve(exercise.id, exercise.catalogKey)
        art.groups.sortedByDescending { group -> group.items.any { it.id == shown } }
    }

    fun pick(id: String?) {
        vm.app.scope.launch { vm.app.illustrations.pick(key, id) }
        // Con la ruta, un segundo toque durante la animación no cierra también la pantalla anterior.
        nav.popBackStack<IllustrationRoute>(inclusive = true)
    }

    Screen(title, onBack = { nav.popBackStack() }, subtitle = exercise.name) { padding ->
        LazyVerticalGrid(
            GridCells.Fixed(3),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(Seam),
            verticalArrangement = Arrangement.spacedBy(Seam),
        ) {
            item(key = "scope", span = { GridItemSpan(maxLineSpan) }, contentType = "scope") {
                Text(
                    scopeText(exercise, key), Modifier.padding(horizontal = Gutter, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item(key = "automatic", span = { GridItemSpan(maxLineSpan) }, contentType = "option") {
                Option("Automática", automatic.describe(exercise, key), own == null, { ExerciseBadge(exercise, entry = key, art = automatic) }) {
                    pick(null)
                }
            }
            item(key = "muscle", span = { GridItemSpan(maxLineSpan) }, contentType = "option") {
                Option("Muñeco de músculos", exercise.muscle.label, own == Illustrations.NONE, { MuscleBadge(exercise.muscle) }) {
                    pick(Illustrations.NONE)
                }
            }
            groups.forEach { group ->
                item(key = "group-${group.label}", span = { GridItemSpan(maxLineSpan) }, contentType = "title") { SectionTitle(group.label) }
                items(group.items, key = { it.id }, contentType = { "illustration" }) { item ->
                    Cell(item, own == item.id) { pick(item.id) }
                }
            }
        }
    }
}

private fun scopeText(exercise: Exercise, key: String): String = when {
    key.startsWith("p") -> "Solo en este día. Los entrenos que empieces desde él la heredan."
    key.startsWith("w") -> "Solo en este entreno."
    exercise.photoPath != null -> "Se verá en todas partes, salvo donde elijas otra. Mientras el ejercicio tenga foto propia, saldrá la foto."
    else -> "Se verá en todas partes, salvo donde elijas otra."
}

@Composable
private fun Option(title: String, detail: String, on: Boolean, badge: @Composable () -> Unit, onClick: () -> Unit) {
    ListRow(
        title,
        Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow).semantics { selected = on; role = Role.RadioButton },
        detail = detail,
        leading = badge,
        trailing = { RadioButton(on, null) },
        onClick = onClick,
    )
}

@Composable
private fun Cell(item: IllustrationItem, on: Boolean, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.background(if (on) gym.obi else colors.surfaceContainerHigh).selectable(on, role = Role.RadioButton, onClick = onClick)
    ) {
        Illustration(item.id, onObi = on, Modifier.fillMaxWidth().aspectRatio(1f), small = false)
        Text(
            item.label,
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (on) gym.onObi else colors.onSurface,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
