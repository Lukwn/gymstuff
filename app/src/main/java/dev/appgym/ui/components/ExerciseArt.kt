package dev.appgym.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.appgym.app
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Illustrations
import dev.appgym.domain.loadText
import dev.appgym.ui.theme.gym
import java.io.File

@Composable
fun illustrations(): Illustrations {
    val state by LocalContext.current.app.illustrations.state.collectAsStateWithLifecycle()
    return state
}

/** La foto propia manda salvo que se haya elegido otra cosa para la entrada. */
internal fun Illustrations.photo(exercise: Exercise, entry: String?): String? =
    exercise.photoPath?.takeIf { entry == null || picked(entry) == null }

/** Qué enseña [ExerciseBadge], en palabras. */
fun Illustrations.describe(exercise: Exercise, entry: String? = null): String =
    if (photo(exercise, entry) != null) "Tu foto"
    else resolve(exercise.id, exercise.catalogKey, entry)?.let(::label) ?: "Muñeco de músculos"

/** kg de la serie más pesada registrada de un ejercicio. */
@Composable
fun heaviestWeight(exerciseId: Long): Double? {
    val weights by LocalContext.current.app.maxWeights.collectAsStateWithLifecycle()
    return weights[exerciseId]
}

/**
 * Imagen de un ejercicio en las listas. [entry]: `planKey` o `workoutKey` de la fila, por si tiene ilustración propia.
 * [weightKg]: el de los discos; sin él, el de la serie más pesada.
 */
@Composable
fun ExerciseBadge(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    entry: String? = null,
    size: Dp = 48.dp,
    art: Illustrations = illustrations(),
    weightKg: Double? = null,
) {
    val photo = art.photo(exercise, entry)
    val id = art.resolve(exercise.id, exercise.catalogKey, entry)
    if (photo == null && id == null) return MuscleBadge(exercise.muscle, modifier, size)
    val scene = if (photo == null) art.plates.scenes[id] else null
    val weight = if (scene == null) null else weightKg ?: heaviestWeight(exercise.id)
    val load = rememberPlateLoad(scene, weight, exercise.barKg)
    val label = exercise.muscle.label + if (scene != null && load != null) ", ${scene.loadText(load)}" else ""
    Box(
        modifier.size(size).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics { contentDescription = label }
    ) {
        if (photo != null) AsyncImage(File(photo), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (id != null) Illustration(id, onObi = false, Modifier.fillMaxSize(), weightKg = weight, barKg = exercise.barKg)
    }
}

private val editCorner = GenericShape { size, _ ->
    moveTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** [ExerciseBadge] que se puede tocar para cambiarla, con una marca que lo avisa. */
@Composable
fun EditableBadge(
    exercise: Exercise, entry: String?, onClick: () -> Unit, modifier: Modifier = Modifier, weightKg: Double? = null,
) {
    val gym = MaterialTheme.gym
    Box(
        modifier.clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "Cambiar ilustración de ${exercise.name}" }
    ) {
        ExerciseBadge(exercise, entry = entry, weightKg = weightKg)
        Box(Modifier.align(Alignment.BottomEnd).size(20.dp).clip(editCorner).background(gym.ink), Alignment.BottomEnd) {
            Icon(Icons.Outlined.Edit, null, Modifier.padding(1.dp).size(9.dp), tint = gym.onInk)
        }
    }
}

/**
 * Dibujo coloreado para un fondo neutro o, con [onObi], para el fondo de acento. El fondo lo pone quien llama.
 * Con [weightKg] y si la ilustración tiene capas, enseña sus discos; [barKg] es lo que el ejercicio pesa sin ellos.
 */
@Composable
fun Illustration(
    id: String, onObi: Boolean, modifier: Modifier = Modifier, small: Boolean = true, description: String? = null,
    weightKg: Double? = null, barKg: Double? = null,
) {
    val scene = if (weightKg == null) null else illustrations().plates.scenes[id]
    val load = rememberPlateLoad(scene, weightKg, barKg)
    if (scene != null && load != null) return PlateArt(id, scene, load, onObi, modifier, small, description)
    val accent = MaterialTheme.gym.obi
    val filter = remember(accent, onObi) { ColorFilter.colorMatrix(ColorMatrix(illustrationMatrix(accent.takeUnless { onObi }))) }
    AsyncImage(
        "file:///android_asset/illustrations/$id${if (small) "_s" else ""}.webp", description, modifier,
        contentScale = ContentScale.Fit, colorFilter = filter,
    )
}

/**
 * Los dibujos traen los grises con R = G = B y la pieza de acento solo en el verde. Con [accent], esa pieza toma su color;
 * sin él, todo queda en grises, para ir sobre el propio acento.
 */
internal fun illustrationMatrix(accent: Color?): FloatArray {
    fun row(c: Float) = floatArrayOf(1 - c, c, 0f, 0f, 0f)
    return row(accent?.red ?: 1f) + row(accent?.green ?: 1f) + row(accent?.blue ?: 1f) + floatArrayOf(0f, 0f, 0f, 1f, 0f)
}
