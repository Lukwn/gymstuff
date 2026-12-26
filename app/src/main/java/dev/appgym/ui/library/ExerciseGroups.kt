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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Muscle
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.LocalRailInset
import dev.appgym.ui.components.MuscleBadge
import dev.appgym.ui.components.Seam
import dev.appgym.ui.theme.SlantLeftShape
import dev.appgym.ui.theme.SlantRightShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.overlapSlantStart
import kotlinx.coroutines.launch

/** Los ejercicios en grupos plegables por músculo. */
@Composable
internal fun GroupedList(
    vm: BrowserVm,
    groups: List<MuscleGroup>,
    state: LazyListState,
    showShortcuts: Boolean,
    bottomSpace: PaddingValues,
    isSelected: ((Exercise) -> Boolean)?,
    trailing: @Composable RowScope.(Exercise) -> Unit,
    onClick: (Exercise) -> Unit,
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
        Modifier.fillMaxSize().padding(top = Seam),
        state = state,
        contentPadding = bottomSpace,
    ) {
        // El surco va dentro de cada fila para que la cabecera fija también lo conserve.
        item(key = "shortcuts", contentType = "shortcuts") {
            // La fila existe siempre, para que los puestos de `headerIndex` no cambien.
            if (showShortcuts) Shortcuts { vm.filters = vm.filters.copy(scope = it) }
        }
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
                        Modifier.animateItem(fadeInSpec = tween(180), placementSpec = null, fadeOutSpec = null).padding(bottom = Seam),
                    )
                }
            }
        }
    }
}

/** Accesos a favoritos y recientes, en una barra partida en diagonal como el buscador. */
@Composable
private fun Shortcuts(onPick: (ListScope) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = Seam).height(52.dp)) {
        Shortcut(
            Icons.Outlined.StarOutline,
            ListScope.FAVORITES.label,
            Modifier.weight(1f).fillMaxHeight().clip(SlantRightShape()),
            Gutter,
        ) { onPick(ListScope.FAVORITES) }
        Shortcut(
            Icons.Outlined.History,
            ListScope.RECENT.label,
            Modifier.weight(1f).fillMaxHeight().overlapSlantStart(8.dp).clip(SlantLeftShape()),
            24.dp,
        ) { onPick(ListScope.RECENT) }
    }
}

@Composable
private fun Shortcut(icon: ImageVector, label: String, modifier: Modifier, start: Dp, onClick: () -> Unit) {
    Row(
        modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = start),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun GroupHeader(group: MuscleGroup, open: Boolean, chosen: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    val secondary = if (open) gym.onObi else colors.onSurfaceVariant
    val count = group.items.size
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(bottom = Seam)
            .heightIn(min = 68.dp)
            .background(if (open) gym.obi else colors.surfaceContainerLow)
            .clickable(onClick = onClick)
            .semantics {
                heading()
                stateDescription = if (open) "Desplegado" else "Plegado"
            }
            .padding(end = Gutter + LocalRailInset.current),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.clearAndSetSemantics {}) { MuscleBadge(group.muscle, Modifier.clip(SlantRightShape()), 68.dp) }
        Column(Modifier.weight(1f)) {
            Text(
                group.muscle.label,
                style = MaterialTheme.typography.headlineMedium,
                color = if (open) gym.onObi else colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (chosen > 0) {
                Text(
                    if (chosen == 1) "1 elegido" else "$chosen elegidos",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (open) gym.onObi else colors.primary,
                )
            }
        }
        Text(
            "$count",
            Modifier.semantics { contentDescription = if (count == 1) "1 ejercicio" else "$count ejercicios" },
            style = MaterialTheme.typography.headlineSmall,
            color = secondary,
        )
        Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(24.dp), tint = secondary)
    }
}
