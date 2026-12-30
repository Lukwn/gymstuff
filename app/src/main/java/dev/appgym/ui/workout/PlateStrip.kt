package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Fmt
import dev.appgym.domain.PlateLoad
import dev.appgym.domain.PlateScene
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.emptyWeight
import dev.appgym.domain.loadText
import dev.appgym.domain.perSideText
import dev.appgym.ui.components.Illustration
import dev.appgym.ui.components.OneLine
import dev.appgym.ui.components.rememberPlateLoad
import dev.appgym.ui.figure.MuscleBadge
import dev.appgym.ui.library.BarWeightMenu
import dev.appgym.ui.theme.gym
import java.io.File

internal val ExerciseArtSize = 176.dp

/**
 * El dibujo del ejercicio sobre el acento, con los discos de [weightKg]; sin ilustración, la foto propia o el músculo.
 * Tocarlo cambia la ilustración.
 */
@Composable
internal fun ExercisePanel(
    exercise: Exercise, illustration: String?, photo: String?, scene: PlateScene?, weightKg: Double?, onClick: () -> Unit,
) {
    val load = rememberPlateLoad(scene, weightKg ?: 0.0, exercise.barKg)
    val description = "Cambiar ilustración de ${exercise.name}" +
        if (scene != null && load != null) ", ${scene.loadText(load)}" else ""
    Box(
        Modifier
            .size(ExerciseArtSize)
            .clipToBounds()
            .background(MaterialTheme.gym.obi)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        if (photo != null) AsyncImage(File(photo), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (illustration != null) Illustration(
            illustration, onObi = true, Modifier.fillMaxSize(), small = false,
            weightKg = if (scene == null) null else weightKg ?: 0.0, barKg = exercise.barKg,
        )
        else MuscleBadge(exercise.muscle, size = ExerciseArtSize, onObi = true)
    }
}

/**
 * Discos en texto bajo la cifra del peso, con el menú para cambiar la barra; el dibujo va en [ExercisePanel].
 * [onBar] recibe lo que pesa sin discos, en kg.
 */
@Composable
internal fun InlinePlates(
    exercise: Exercise, scene: PlateScene, weightKg: Double?, unit: WeightUnit,
    onBar: (Double?) -> Unit,
) {
    val load = rememberPlateLoad(scene, weightKg ?: 0.0, exercise.barKg) ?: return
    var open by remember { mutableStateOf(false) }
    val ink = LocalContentColor.current
    val empty = emptyWeight(exercise.barKg, scene, unit)
    val text = when {
        load.below -> if (scene.bar) "Pesa menos que la barra (${Fmt.num(empty)} ${unit.label})" else "No llega a ${Fmt.num(empty)} ${unit.label}"
        load.perSide.isEmpty() -> when {
            empty == 0.0 -> if (scene.bar) "Sin barra" else "Sin discos"
            scene.bar -> "Solo barra (${Fmt.num(empty)} ${unit.label})"
            else -> "${Fmt.num(empty)} ${unit.label} sin discos"
        }
        else -> buildString {
            append(perSideText(load.perSide))
            if (!load.exact) append(" · faltan ${Fmt.num(load.missing)} ${unit.label}")
            else if (scene.sides > 1 && load.perSide.distinct().size <= 2) append(" por lado")
        }
    }
    Box {
        Row(
            Modifier
                .height(34.dp)
                .clickable(role = Role.Button, onClickLabel = "Cambiar peso de la barra") { open = true }
                .semantics(mergeDescendants = true) { contentDescription = scene.loadText(load) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OneLine(
                text,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f, fill = false),
                color = ink,
                min = 10,
            )
            Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp), tint = ink)
        }
        BarWeightMenu(open, { open = false }, scene, unit, onBar)
    }
}
