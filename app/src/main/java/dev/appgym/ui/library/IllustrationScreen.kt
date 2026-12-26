package dev.appgym.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.domain.IllustrationItem
import dev.appgym.domain.Illustrations
import dev.appgym.domain.choosing
import dev.appgym.domain.exerciseKey
import dev.appgym.domain.planKey
import dev.appgym.domain.workoutKey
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
import dev.appgym.ui.theme.SlantLeftShape
import dev.appgym.ui.theme.SlantRightShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.overlapSlantStart
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private class IllustrationVm(val app: App, exerciseId: Long) : ViewModel() {
    val exercise = app.db.exercises().observe(exerciseId).state(null)

    /** Claves de todas las filas de día y de entreno del ejercicio. */
    val entries = combine(app.db.exercises().planIds(exerciseId), app.db.exercises().workoutEntryIds(exerciseId)) { plans, workouts ->
        plans.map(::planKey) + workouts.map(::workoutKey)
    }.state(null)
}

/** Una elección general a la espera de saber qué hacer con las filas [others]. */
private class Pending(val id: String?, val others: List<String>)

/** Cambia la ilustración del ejercicio o, si se abre desde una fila de un día o de un entreno, solo la de ella. */
@Composable
internal fun IllustrationScreen(nav: NavController, route: IllustrationRoute) {
    val vm = appViewModel { IllustrationVm(it, route.exerciseId) }
    val loaded by vm.exercise.collectAsStateWithLifecycle()
    val rows by vm.entries.collectAsStateWithLifecycle()
    val art = illustrations()
    var onlyHere by rememberSaveable { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pending?>(null) }
    val title = "Elegir ilustración"
    val exercise = loaded
    val entries = rows
    if (exercise == null || entries == null || art.groups.isEmpty()) return Screen(title, onBack = { nav.popBackStack() }) { Loading() }

    val key = route.entry?.takeIf { onlyHere } ?: exerciseKey(exercise.id)
    val entry = key.takeIf { onlyHere }
    val own = art.picked(key)
    /** Lo que se vería sin elegir nada aquí. */
    val automatic = remember(art, key) { art.copy(picks = art.picks - key) }
    /** Sin foto ni nada en el catálogo, lo que sale por defecto ya es el muñeco: sobra una de las dos opciones. */
    val plain = !onlyHere && exercise.photoPath == null && art.exercises[exercise.catalogKey] == null
    // Solo al abrir: si cambiara con la elección, la cuadrícula se reordenaría mientras se cierra la pantalla.
    val groups = remember(art.groups) {
        val shown = art.resolve(exercise.id, exercise.catalogKey, route.entry) ?: art.exercises[exercise.catalogKey]
        art.groups.sortedByDescending { group -> group.items.any { it.id == shown } }
    }

    fun save(id: String?, clear: List<String> = emptyList()) {
        vm.app.scope.launch { vm.app.illustrations.pick(key, id, clear) }
        // Con la ruta, un segundo toque durante la animación no cierra también la pantalla anterior.
        nav.popBackStack<IllustrationRoute>(inclusive = true)
    }

    fun pick(id: String?) {
        if (onlyHere) return save(id)
        val next = art.copy(picks = art.picks.choosing(key, id)).resolve(exercise.id, exercise.catalogKey)
        val others = art.overriding(entries, next)
        if (others.isEmpty()) save(id) else pending = Pending(id, others)
    }

    Screen(title, onBack = { nav.popBackStack() }, subtitle = exercise.name) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            route.entry?.let { ScopeSelector(it, onlyHere) { here -> onlyHere = here } }
            LazyVerticalGrid(
                GridCells.Fixed(3),
                Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding()),
                horizontalArrangement = Arrangement.spacedBy(Seam),
                verticalArrangement = Arrangement.spacedBy(Seam),
            ) {
                item(key = "scope", span = { GridItemSpan(maxLineSpan) }, contentType = "scope") {
                    Text(
                        scopeText(exercise, entry, route.entry?.takeIf { art.picked(it) != null }),
                        Modifier.padding(horizontal = Gutter, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!plain) item(key = "automatic", span = { GridItemSpan(maxLineSpan) }, contentType = "option") {
                    Option(
                        if (onlyHere) "La del ejercicio" else "Por defecto", automatic.describe(exercise, entry), own == null,
                        { ExerciseBadge(exercise, entry = entry, art = automatic) },
                    ) { pick(null) }
                }
                item(key = "muscle", span = { GridItemSpan(maxLineSpan) }, contentType = "option") {
                    val on = own == Illustrations.NONE || (plain && own == null)
                    Option("Muñeco de músculos", exercise.muscle.label, on, { MuscleBadge(exercise.muscle) }) {
                        pick(Illustrations.NONE.takeUnless { plain })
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

    pending?.let { choice ->
        AlertDialog(
            onDismissRequest = { pending = null },
            shape = MaterialTheme.shapes.medium,
            title = { Text("Hay otras elegidas aparte", style = MaterialTheme.typography.headlineSmall) },
            text = { Text(othersText(choice.others, route.entry)) },
            confirmButton = { TextButton({ pending = null; save(choice.id, choice.others) }) { Text("Cambiar también") } },
            dismissButton = { TextButton({ pending = null; save(choice.id) }) { Text("Dejar aparte") } },
        )
    }
}

/** En todas partes o solo en la fila [entry] desde la que se abrió. */
@Composable
private fun ScopeSelector(entry: String, onlyHere: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(52.dp).selectableGroup()) {
        Segment("En todas partes", !onlyHere, Modifier.weight(1f).clip(SlantRightShape())) { onChange(false) }
        // El corte mide 13 dp: solapar 8 deja el surco de [Seam]. El texto de este lado es el más largo.
        Segment(
            if (entry.startsWith("w")) "Solo en este entreno" else "Solo en este día", onlyHere,
            Modifier.weight(1.2f).overlapSlantStart(8.dp).clip(SlantLeftShape()),
        ) { onChange(true) }
    }
}

@Composable
private fun Segment(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxHeight().background(if (on) gym.obi else colors.surfaceContainerHigh)
            .selectable(on, role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val style = MaterialTheme.typography.headlineSmall
        Text(
            text, style = style, color = if (on) gym.onObi else colors.onSurface, maxLines = 1, softWrap = false,
            // Con la letra del sistema ampliada, el texto encoge en vez de cortarse.
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
        )
    }
}

/** [entry]: la fila en la que se está cambiando, o null si es en general. [ownRow]: la de origen, si tiene elección propia. */
private fun scopeText(exercise: Exercise, entry: String?, ownRow: String?): String = when {
    entry == null -> listOfNotNull(
        if (exercise.photoPath != null) "Este ejercicio tiene foto propia y es lo que se ve. Quítala en Editar para que salga la ilustración."
        else "Se verá en todos tus entrenos y rutinas, también en los pasados.",
        ownRow?.let { "Este ${if (it.startsWith("w")) "entreno" else "día"} tiene ahora una distinta." },
    ).joinToString(" ")
    entry.startsWith("w") -> "Solo cambia en este entreno. El resto sigue con la del ejercicio."
    else -> "Solo cambia en este día y en los entrenos que empieces desde él."
}

internal fun othersText(others: List<String>, entry: String?): String {
    fun count(prefix: String, one: String, many: String) =
        others.count { it.startsWith(prefix) }.takeIf { it > 0 }?.let { "$it ${if (it == 1) one else many}" }
    val origin = entry?.takeIf { it in others }?.let { "este ${if (it.startsWith("w")) "entreno" else "día"}" }
    if (origin != null && others.size == 1) return "En $origin elegiste otra ilustración. Puedes cambiarla también o dejarla como está."
    val where = listOfNotNull(count("w", "entreno", "entrenos"), count("p", "día de rutina", "días de rutina")).joinToString(" y ")
    val here = origin?.let { ", incluido $it" }.orEmpty()
    return "En $where elegiste otra ilustración$here. Puedes cambiarla también ahí o dejarla como está."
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
