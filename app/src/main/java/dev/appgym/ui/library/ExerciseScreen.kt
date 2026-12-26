package dev.appgym.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.SetRow
import dev.appgym.data.repo.AppSettings
import dev.appgym.domain.Fmt
import dev.appgym.domain.Metric
import dev.appgym.domain.PlateScene
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.exerciseKey
import dev.appgym.domain.loadText
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Illustration
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.MuscleBadge
import dev.appgym.ui.components.MuscleMap
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.Seam
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.heaviestWeight
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.rememberPlateLoad
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ExerciseEditRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.theme.SlantLeftShape
import dev.appgym.ui.theme.SlantParallelogramShape
import dev.appgym.ui.theme.SlantRightShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.overlapSlantStart
import dev.appgym.ui.workout.noPadding
import dev.appgym.ui.workout.pastSessions
import dev.appgym.ui.workout.weightStepKg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

private class ExerciseDetail(
    val exercise: Exercise,
    val sessions: List<List<SetRow>>,
    val bestOneRm: Double?,
)

private class ExerciseVm(val app: App, id: Long) : ViewModel() {
    val detail = combine(
        app.db.exercises().observe(id),
        app.db.workouts().setRowsOf(id),
    ) { exercise, rows ->
        exercise?.let { ExerciseDetail(it, pastSessions(rows), Metric.ONE_REP_MAX.ofSession(rows)) }
    }.flowOn(Dispatchers.Default).state(null)
}

@Composable
internal fun ExerciseScreen(nav: NavController, id: Long) {
    val vm = appViewModel { ExerciseVm(it, id) }
    val current by vm.detail.collectAsStateWithLifecycle()
    val settings by vm.app.settings.state.collectAsStateWithLifecycle()
    val art = illustrations()
    val heaviest = heaviestWeight(id)
    val scope = rememberCoroutineScope()
    /** Veces usado; distinto de null = pidiendo confirmación para eliminar. */
    var deleting by rememberSaveable { mutableStateOf<Int?>(null) }

    val detail = current ?: return Screen("Ejercicio", onBack = { nav.popBackStack() }) { Loading() }
    val exercise = detail.exercise
    val app = vm.app
    val dao = app.db.exercises()
    fun update(updated: Exercise) = app.scope.launch { dao.update(updated) }
    fun chooseIllustration() = nav.navigate(IllustrationRoute(id))

    Screen(
        exercise.name,
        onBack = { nav.popBackStack() },
        subtitle = (exercise.nameEn ?: exercise.alias).takeIf { it.isNotBlank() && it != exercise.name },
        actions = {
            FavoriteButton(exercise.isFavorite, exercise.name) { toggleFavorite(app, id) }
            OverflowMenu(buildList {
                add(MenuItem("Editar", Icons.Outlined.Edit) { nav.navigate(ExerciseEditRoute(id)) })
                add(MenuItem("Cambiar ilustración", Icons.Outlined.Image) { chooseIllustration() })
                add(
                    MenuItem(
                        if (exercise.isArchived) "Desarchivar" else "Archivar",
                        if (exercise.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                    ) { update(exercise.copy(isArchived = !exercise.isArchived)) }
                )
                if (exercise.isCustom) add(MenuItem("Eliminar", Icons.Outlined.Delete, danger = true) {
                    scope.launch { deleting = dao.usage(id) }
                })
            })
        },
        bottomBar = {
            ResultsBar(detail.bestOneRm, settings.weightUnit) { nav.navigate(ExerciseStatsRoute(id)) }
        },
    ) { padding ->
        val steps = remember(exercise.instructions) { exercise.instructions.split('\n').map { it.trim() }.filter { it.isNotEmpty() } }
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Seam)) {
            if (exercise.isArchived) item { Tag("Archivado", modifier = Modifier.padding(horizontal = Gutter)) }
            item {
                val illustration = art.resolve(id, exercise.catalogKey)
                when {
                    exercise.photoPath != null -> ExercisePhoto(exercise.photoPath, exercise.name)
                    illustration != null -> Artwork(illustration, art.label(illustration), exercise.barKg, heaviest.takeIf { exercise.tracks.weight }) {
                        chooseIllustration()
                    }
                    else -> NoArtwork(exercise) { chooseIllustration() }
                }
            }
            item { Muscles(exercise) }
            item { Facts(exercise) }
            if (exercise.tracks.weight) item {
                WeightStepPanel(exercise.weightStepKg, detail.sessions, settings) { app.scope.launch { dao.setWeightStep(id, it) } }
            }
            val scene = art.resolve(id, exercise.catalogKey)?.let { art.plates.scenes[it] }
            if (exercise.tracks.weight && scene != null) item {
                BarWeightPanel(scene, exercise.barKg, heaviest, settings.weightUnit) { app.scope.launch { dao.setBarWeight(id, it) } }
            }
            if (steps.isNotEmpty()) item { SectionTitle("Técnica") }
            itemsIndexed(steps) { i, step ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "${i + 1}",
                        Modifier.widthIn(min = 20.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(step, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item { SectionTitle("Nota personal") }
            item {
                var note by remember(exercise.id) { mutableStateOf(exercise.note) }
                NoteField(
                    note,
                    { note = it; update(exercise.copy(note = note)) },
                    "Ajuste de la máquina, agarre, sensaciones",
                    Modifier.padding(horizontal = Gutter).padding(bottom = 16.dp),
                )
            }
        }
    }

    deleting?.let { uses ->
        ConfirmDialog(
            "Eliminar ejercicio",
            if (uses == 0) "Desaparecerá también de las rutinas que lo incluyan. No se puede deshacer."
            else "Aparece $uses ${if (uses == 1) "vez" else "veces"} en tus entrenos y se borrarán esas series. " +
                "Para conservar el historial, mejor archívalo.",
            "Eliminar",
            { deleting = null },
        ) {
            val context = app.applicationContext
            app.scope.launch {
                dao.delete(exercise)
                exercise.photoPath?.let { deleteExercisePhoto(context, it) }
                app.illustrations.pick(exerciseKey(id), null)
            }
            nav.popBackStack()
        }
    }
}

@Composable
private fun Artwork(id: String, label: String?, barKg: Double?, weightKg: Double?, onEdit: () -> Unit) {
    val gym = MaterialTheme.gym
    val scene = illustrations().plates.scenes[id]
    val load = rememberPlateLoad(scene, weightKg, barKg)
    val description = if (scene != null && load != null) "$label, ${scene.loadText(load)}" else label
    Box(Modifier.fillMaxWidth().aspectRatio(1f).background(gym.obi)) {
        Illustration(
            id, onObi = true, Modifier.fillMaxSize(), small = false, description = description, weightKg = weightKg, barKg = barKg,
        )
        Row(
            Modifier.align(Alignment.BottomEnd).height(48.dp).clip(SlantLeftShape()).background(gym.ink)
                .clickable(role = Role.Button, onClick = onEdit)
                .clearAndSetSemantics { contentDescription = "Cambiar ilustración" }
                .padding(start = 22.dp, end = Gutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp), tint = gym.onInk)
            Text("Cambiar", style = MaterialTheme.typography.headlineSmall, color = gym.onInk)
        }
    }
}

/** Hueco de la ilustración cuando no hay ninguna: toda la franja lleva a elegirla. */
@Composable
private fun NoArtwork(exercise: Exercise, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    Row(
        Modifier.fillMaxWidth().heightIn(min = 88.dp).height(IntrinsicSize.Min)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clip(SlantRightShape()).background(gym.obi)
                .padding(start = Gutter, end = 24.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MuscleBadge(exercise.muscle)
            Column {
                Text("Sin ilustración", style = MaterialTheme.typography.headlineSmall, color = gym.onObi)
                Text("Elige una y se verá en todos tus entrenos.", style = MaterialTheme.typography.bodySmall, color = gym.onObi)
            }
        }
        // El corte mide un cuarto del alto: con 88 dp, solapar 17 deja el surco de [Seam].
        Box(
            Modifier.fillMaxHeight().overlapSlantStart(17.dp).clip(SlantLeftShape()).background(gym.ink)
                .padding(start = 28.dp, end = Gutter),
            contentAlignment = Alignment.Center,
        ) { Text("Elegir", style = MaterialTheme.typography.headlineSmall, color = gym.onInk) }
    }
}

private val weightSteps = listOf(0.5, 1.0, 1.25, 2.0, 2.5, 4.0, 5.0, 10.0, 20.0)

/** [onPick] recibe kg; null = automático. */
@Composable
private fun WeightStepPanel(own: Double?, sessions: List<List<SetRow>>, settings: AppSettings, onPick: (Double?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val unit = settings.weightUnit
    val automatic = remember(sessions, settings) { weightStepKg(null, sessions, settings) }
    val value = if (own != null) Fmt.weight(own, unit) else "Automático (${Fmt.weight(automatic, unit)})"
    Panel(padding = noPadding) {
        ListRow(
            "Salto de peso",
            detail = "Para las sugerencias y los botones − y +",
            trailing = {
                Box {
                    Text(value, style = MaterialTheme.typography.titleSmall)
                    OptionMenu(
                        open, { open = false }, weightSteps, { "${Fmt.num(it)} ${unit.label}" },
                        { picked -> onPick(picked?.let { Fmt.toKg(it, unit) }) }, none = "Automático",
                    )
                }
            },
            onClick = { open = true },
        )
    }
}

/** [onPick] recibe kg; null = lo de la ilustración. */
@Composable
private fun BarWeightPanel(
    scene: PlateScene, barKg: Double?, heaviestKg: Double?, unit: WeightUnit, onPick: (Double?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val load = rememberPlateLoad(scene, heaviestKg, barKg)
    val detail = if (heaviestKg == null || load == null) "Para saber qué discos poner" else
        "Tu serie más pesada, ${Fmt.weight(heaviestKg, unit)}: " +
            if (load.below) "no llega a lo que pesa sin discos" else scene.loadText(load)
    val value = when {
        barKg == null -> automaticBar(scene, unit)
        barKg == 0.0 -> uncounted(scene)
        else -> Fmt.weight(barKg, unit)
    }
    Panel(padding = noPadding) {
        ListRow(
            if (scene.bar) "Peso de la barra" else "Peso sin discos",
            detail = detail,
            trailing = {
                Box {
                    Text(value, style = MaterialTheme.typography.titleSmall)
                    BarWeightMenu(open, { open = false }, scene, unit, onPick)
                }
            },
            onClick = { open = true },
        )
    }
}

@Composable
private fun ResultsBar(bestOneRm: Double?, unit: WeightUnit, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(top = Seam)
            .background(gym.ink)
            .navigationBarsPadding()
            .height(60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Insights, null, Modifier.size(20.dp), tint = gym.onInk)
            Text("Resultados", style = MaterialTheme.typography.headlineMedium, color = gym.onInk)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (bestOneRm != null) {
                Text(
                    "1RM ${Fmt.num(bestOneRm * unit.perKg, 1)} ${unit.label}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = gym.onInk.copy(alpha = 0.88f),
                )
            }
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp), tint = gym.onInk)
        }
    }
}

@Composable
private fun Muscles(exercise: Exercise) {
    val load = remember(exercise.muscle, exercise.secondary) {
        exercise.secondary.associateWith { 0.45f } + (exercise.muscle to 1f)
    }
    Panel {
        MuscleMap(load, Modifier.widthIn(max = 320.dp).align(Alignment.CenterHorizontally))
        Text(exercise.muscle.label, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.headlineLarge)
        if (exercise.secondary.isNotEmpty()) Text(
            "También ${exercise.secondary.joinToString(", ") { it.label.lowercase() }}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private class FactItem(val icon: ImageVector, val label: String, val value: String)

/** Metadatos en celdas diagonales con icono de categoría en lugar de etiquetas repetitivas. */
@Composable
private fun Facts(exercise: Exercise) {
    val items = listOfNotNull(
        FactItem(Icons.Outlined.FitnessCenter, "Equipo", exercise.equipment.label),
        exercise.mechanic?.let { FactItem(Icons.Outlined.Hub, "Mecánica", it.label) },
        exercise.force?.let { FactItem(Icons.Outlined.SwapHoriz, "Fuerza", it.label) },
        FactItem(Icons.Outlined.Adjust, "Categoría", exercise.category.label),
        exercise.level?.let { FactItem(Icons.Outlined.SignalCellularAlt, "Nivel", it.label) },
    )
    val rows = remember(items) {
        if (items.size > 3) listOf(items.take(3), items.drop(3)) else listOf(items)
    }
    Column(verticalArrangement = Arrangement.spacedBy(Seam)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(Seam)) {
                row.forEachIndexed { i, item ->
                    val shape = when {
                        row.size == 1 -> MaterialTheme.shapes.small
                        i == 0 -> SlantRightShape(0.20f)
                        i == row.lastIndex -> SlantLeftShape(0.20f)
                        else -> SlantParallelogramShape(0.20f)
                    }
                    val weight = if (row.size == 3 && i == 1) 1.2f else 1f
                    Box(
                        Modifier
                            .weight(weight)
                            .fillMaxHeight()
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 12.dp)
                            .semantics { contentDescription = "${item.label}: ${item.value}" },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(item.icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                item.value,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
