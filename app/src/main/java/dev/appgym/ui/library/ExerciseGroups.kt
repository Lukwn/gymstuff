package dev.appgym.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Muscle
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.figure.MuscleBadge
import kotlinx.coroutines.launch

/** Los ejercicios en grupos plegables por músculo. */
@Composable
internal fun GroupedList(
    vm: BrowserVm,
    groups: List<MuscleGroup>,
    state: LazyListState,
    bottomSpace: PaddingValues,
    isSelected: ((Exercise) -> Boolean)?,
    trailing: @Composable RowScope.(Exercise) -> Unit,
    onClick: (Exercise) -> Unit,
    menu: ((Exercise) -> List<MenuItem>)? = null,
) {
    val open = vm.open
    val scope = rememberCoroutineScope()

    // Atrás pliega todo y deja a la vista el grupo que se estaba mirando.
    BackHandler(groups.any { it.muscle in open }) {
        val muscle = groups.groupAt(state.firstVisibleItemIndex, open)
        vm.open = emptySet()
        if (muscle != null) state.requestScrollToItem(groups.headerIndex(muscle, emptySet()))
    }

    fun toggle(muscle: Muscle) {
        val index = groups.headerIndex(muscle, open)
        if (muscle in open) {
            vm.open = open - muscle
            // Si no, al desaparecer las filas la lista saltaría.
            if (state.firstVisibleItemIndex > index) state.requestScrollToItem(index)
        } else {
            vm.open = open + muscle
            scope.launch {
                // Espera a que la lista tenga las filas nuevas.
                withFrameNanos {}
                state.animateScrollToItem(index)
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = bottomSpace,
    ) {
        // Los accesos a favoritos y recientes están en los filtros de arriba; el hueco mantiene los puestos de `headerIndex`.
        item(key = "shortcuts", contentType = "shortcuts") {}
        groups.forEach { group ->
            val expanded = group.muscle in open
            stickyHeader(key = group.muscle.name, contentType = "group") {
                GroupHeader(group, expanded, isSelected?.let { group.items.count(it) } ?: 0) { toggle(group.muscle) }
            }
            if (expanded) {
                itemsIndexed(group.items, key = { _, e -> e.id }, contentType = { _, _ -> "exercise" }) { index, exercise ->
                    ExerciseRow(
                        exercise,
                        exercise.equipment.label + if (index < group.used) " · Reciente" else "",
                        isSelected,
                        trailing,
                        onClick,
                        Modifier.animateItem(fadeInSpec = tween(180), placementSpec = null, fadeOutSpec = null),
                        menu,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(group: MuscleGroup, open: Boolean, chosen: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val count = group.items.size
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (open) colors.surfaceContainerHigh else colors.background)
            .clickable(onClick = onClick)
            .semantics {
                heading()
                stateDescription = if (open) "Desplegado" else "Plegado"
            }
            .ruleBottom(colors.outlineVariant)
            .heightIn(min = 72.dp)
            .padding(end = Gutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.clearAndSetSemantics {}) { MuscleBadge(group.muscle, size = 72.dp) }
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(
                group.muscle.label,
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (chosen > 0) {
                Text(
                    if (chosen == 1) "1 elegido" else "$chosen elegidos",
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Text(
            "$count",
            Modifier.semantics { contentDescription = if (count == 1) "1 ejercicio" else "$count ejercicios" },
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onSurfaceVariant,
        )
    }
}
