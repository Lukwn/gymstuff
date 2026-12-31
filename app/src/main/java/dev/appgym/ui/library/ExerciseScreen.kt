package dev.appgym.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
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
import dev.appgym.domain.emptyWeight
import dev.appgym.domain.exerciseKey
import dev.appgym.domain.loadText
import dev.appgym.ui.components.CartelPoster
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.NoteField
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.PosterArt
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.Tag
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.describe
import dev.appgym.ui.components.heaviestWeight
import dev.appgym.ui.components.illustrations
import dev.appgym.ui.components.rememberPlateLoad
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.components.state
import dev.appgym.ui.figure.MuscleRoles
import dev.appgym.ui.nav.ExerciseEditRoute
import dev.appgym.ui.nav.ExerciseStatsRoute
import dev.appgym.ui.nav.IllustrationRoute
import dev.appgym.ui.programs.UnilateralRow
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

    val list = rememberLazyListState()
    // El nombre va en el cartel de la ficha; la barra lo recoge cuando ese cartel ya ha salido.
    val passed by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 } }

    Screen(
        if (passed) exercise.name else "",
        onBack = { nav.popBackStack() },
        actions = {
            FavoriteButton(exercise.isFavorite, exercise.name) { toggleFavorite(app, id) }
            OverflowMenu(buildList {
                add(MenuItem("Editar", Icons.Outlined.Edit) { nav.navigate(ExerciseEditRoute(id)) })
                add(MenuItem("Cambiar ilustración", Icons.Outlined.Image) { chooseIllustration() })
                add(
                    MenuItem(
                        if (exercise.isArchived) "Desarchivar" else "Archivar",
                        if (exercise.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                    ) { toggleArchived(app, id) }
                )
                if (exercise.isCustom) add(MenuItem("Eliminar", Icons.Outlined.Delete, danger = true) {
                    scope.launch { deleting = dao.usage(id) }
                })
            })
        },
    ) { padding ->
        val steps = remember(exercise.instructions) { exercise.instructions.split('\n').map { it.trim() }.filter { it.isNotEmpty() } }
        val illustration = art.resolve(id, exercise.catalogKey)
        LazyColumn(state = list, contentPadding = padding) {
            item {
                Poster(
                    exercise,
                    when {
                        exercise.photoPath != null -> PosterArt(photo = exercise.photoPath)
                        illustration != null ->
                            PosterArt(illustration, weightKg = heaviest.takeIf { exercise.tracks.weight }, barKg = exercise.barKg)
                        else -> null
                    },
                )
            }
            item { Records(heaviest.takeIf { exercise.tracks.weight }, detail.bestOneRm, settings.weightUnit) }
            item {
                val count = detail.sessions.size
                NavRow("Resultados", if (count == 0) null else "$count ${if (count == 1) "sesión" else "sesiones"}") {
                    nav.navigate(ExerciseStatsRoute(id))
                }
            }
            item { NavRow("Cambiar ilustración", art.describe(exercise)) { chooseIllustration() } }
            item { NavRow("Editar", "Músculos, equipo, qué se mide") { nav.navigate(ExerciseEditRoute(id)) } }
            if (exercise.tracks.weight) item {
                WeightStepRow(exercise.weightStepKg, detail.sessions, settings) { app.scope.launch { dao.setWeightStep(id, it) } }
            }
            val scene = illustration?.let { art.plates.scenes[it] }
            if (exercise.tracks.weight && scene != null) item {
                BarWeightRow(scene, exercise.barKg, heaviest, settings.weightUnit) { app.scope.launch { dao.setBarWeight(id, it) } }
            }
            item { UnilateralRow(exercise.unilateral) { app.scope.launch { dao.setUnilateral(id, it) } } }
            item { SectionTitle("Músculos") }
            item { MuscleRoles(exercise.muscle, exercise.secondary) }
            item { Facts(exercise) }
            if (steps.isNotEmpty()) item { SectionTitle("Técnica") }
            itemsIndexed(steps) { i, step ->
                val line = MaterialTheme.colorScheme.outlineVariant
                Row(
                    Modifier.fillMaxWidth().then(if (i == 0) Modifier else Modifier.ruleTop(line, Gutter))
                        .padding(horizontal = Gutter, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "${i + 1}",
                        Modifier.widthIn(min = 28.dp),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(step, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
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

    deleting?.let { uses -> DeleteExerciseDialog(app, exercise, uses, { deleting = null }) { nav.popBackStack() } }
}

/** Confirmación según las veces que se haya usado ([uses]); borra también su foto y la ilustración elegida. */
@Composable
internal fun DeleteExerciseDialog(app: App, exercise: Exercise, uses: Int, onDismiss: () -> Unit, onDeleted: () -> Unit = {}) {
    ConfirmDialog(
        "Eliminar ejercicio",
        if (uses == 0) "Desaparecerá también de las rutinas que lo incluyan. No se puede deshacer."
        else "Aparece $uses ${if (uses == 1) "vez" else "veces"} en tus entrenos y se borrarán esas series. " +
            "Para conservar el historial, mejor archívalo.",
        "Eliminar",
        onDismiss,
    ) {
        val context = app.applicationContext
        app.scope.launch {
            app.db.exercises().delete(exercise)
            exercise.photoPath?.let { deleteExercisePhoto(context, it) }
            app.illustrations.pick(exerciseKey(exercise.id), null)
        }
        onDeleted()
    }
}

/** El cartel con el nombre y, debajo, los músculos y lo demás que identifica al ejercicio. */
@Composable
private fun Poster(exercise: Exercise, art: PosterArt?) {
    val colors = MaterialTheme.colorScheme
    val other = (exercise.nameEn ?: exercise.alias).takeIf { it.isNotBlank() && it != exercise.name }
    val muted = SpanStyle(color = colors.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        CartelPoster(
            exercise.name,
            art,
            if (art?.photo == null) Modifier else Modifier.semantics { contentDescription = "Foto de ${exercise.name}" },
            zone = 240.dp,
        )
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(exercise.muscle.label) }
                if (exercise.secondary.isNotEmpty()) {
                    withStyle(muted) { append(" · También ${exercise.secondary.joinToString(", ") { it.label.lowercase() }}") }
                }
            },
            Modifier.padding(horizontal = Gutter).padding(top = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (other != null) Text(
            other,
            Modifier.padding(horizontal = Gutter),
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
        if (exercise.isArchived) Tag("Archivado", modifier = Modifier.padding(start = Gutter, top = 8.dp))
    }
}

/** Las dos marcas, en celdas separadas por filetes; sin ninguna no hay rejilla. */
@Composable
private fun Records(heaviestKg: Double?, bestOneRm: Double?, unit: WeightUnit) {
    if (heaviestKg == null && bestOneRm == null) return
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(Modifier.fillMaxWidth().ruleTop(line).ruleBottom(line).height(IntrinsicSize.Min)) {
        val cell = Modifier.weight(1f).padding(horizontal = Gutter, vertical = 12.dp)
        Stat(heaviestKg?.let { Fmt.weight(it, unit) } ?: "—", "Serie más pesada", cell)
        Box(Modifier.width(1.dp).fillMaxHeight().background(line))
        Stat(bestOneRm?.let { Fmt.oneRepMax(it, unit) } ?: "—", "1RM estimado", cell)
    }
}

@Composable
private fun NavRow(title: String, detail: String?, onClick: () -> Unit) {
    ListRow(
        title,
        detail = detail,
        trailing = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
        onClick = onClick,
    )
}

private val weightSteps = listOf(0.5, 1.0, 1.25, 2.0, 2.5, 4.0, 5.0, 10.0, 20.0)

/** [onPick] recibe kg; null = automático. */
@Composable
private fun WeightStepRow(own: Double?, sessions: List<List<SetRow>>, settings: AppSettings, onPick: (Double?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val unit = settings.weightUnit
    val automatic = remember(sessions, settings) { weightStepKg(null, sessions, settings) }
    ListRow(
        "Salto de peso",
        detail = if (own == null) "Automático, para las sugerencias y los botones − y +" else "Para las sugerencias y los botones − y +",
        trailing = {
            Box {
                Text(Fmt.weight(own ?: automatic, unit), style = MaterialTheme.typography.headlineSmall)
                OptionMenu(
                    open, { open = false }, weightSteps, { "${Fmt.num(it)} ${unit.label}" },
                    { picked -> onPick(picked?.let { Fmt.toKg(it, unit) }) }, none = "Automático",
                )
            }
        },
        onClick = { open = true },
    )
}

/** [onPick] recibe kg; null = lo de la ilustración. */
@Composable
private fun BarWeightRow(scene: PlateScene, barKg: Double?, heaviestKg: Double?, unit: WeightUnit, onPick: (Double?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val load = rememberPlateLoad(scene, heaviestKg, barKg)
    val detail = if (heaviestKg == null || load == null) "Para saber qué discos poner" else
        "Tu serie más pesada, ${Fmt.weight(heaviestKg, unit)}: " +
            if (load.below) "no llega a lo que pesa sin discos" else scene.loadText(load)
    // Va en la unidad elegida, no en kg.
    val empty = emptyWeight(barKg, scene, unit)
    val value = if (empty == 0.0) uncounted(scene) else "${Fmt.num(empty)} ${unit.label}"
    ListRow(
        if (scene.bar) "Peso de la barra" else "Peso sin discos",
        detail = if (barKg == null) "Automático. $detail" else detail,
        trailing = {
            Box {
                Text(value, style = MaterialTheme.typography.headlineSmall)
                BarWeightMenu(open, { open = false }, scene, unit, onPick)
            }
        },
        onClick = { open = true },
    )
}

/** Metadatos en tabla: qué es a la izquierda y su valor a la derecha. */
@Composable
private fun Facts(exercise: Exercise) {
    val items = listOfNotNull(
        "Equipo" to exercise.equipment.label,
        exercise.mechanic?.let { "Mecánica" to it.label },
        exercise.force?.let { "Fuerza" to it.label },
        "Categoría" to exercise.category.label,
        exercise.level?.let { "Nivel" to it.label },
    )
    Column(Modifier.padding(top = 14.dp)) {
        items.forEach { (label, value) ->
            Row(
                Modifier.fillMaxWidth().ruleTop(MaterialTheme.colorScheme.outlineVariant, Gutter).heightIn(min = 48.dp)
                    .padding(horizontal = Gutter, vertical = 8.dp)
                    .clearAndSetSemantics { contentDescription = "$label: $value" },
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(value, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.End)
            }
        }
    }
}
