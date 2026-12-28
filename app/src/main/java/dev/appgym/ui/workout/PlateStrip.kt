package dev.appgym.ui.workout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Fmt
import dev.appgym.domain.PlateLoad
import dev.appgym.domain.PlateScene
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.emptyWeight
import dev.appgym.domain.loadText
import dev.appgym.domain.perSideText
import dev.appgym.ui.components.rememberPlateLoad
import dev.appgym.ui.library.BarWeightMenu

/**
 * Discos por lado dentro de la franja de peso: silueta mínima de la barra, pesos y menú para cambiar la barra.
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
            if (load.perSide.isNotEmpty()) MiniPlates(load.perSide, unit)
            Text(
                text,
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Outlined.ArrowDropDown, null, Modifier.size(18.dp), tint = ink)
        }
        BarWeightMenu(open, { open = false }, scene, unit, onBar)
    }
}

/** Silueta mínima de un extremo de barra cargado con [plates]. */
@Composable
private fun MiniPlates(plates: List<Double>, unit: WeightUnit) {
    val ink = LocalContentColor.current
    val shown = plates.take(6)
    val maxPlate = if (unit == WeightUnit.KG) 25.0 else 45.0
    val widthDp = (16 + shown.size * 6).dp
    Canvas(Modifier.width(widthDp).height(26.dp).padding(vertical = 1.dp)) {
        val mid = size.height / 2f
        val barH = 3.dp.toPx()
        // Eje horizontal de la barra.
        drawRect(ink, Offset(0f, mid - barH / 2f), Size(size.width, barH))
        val stopW = 2.5.dp.toPx()
        val stopH = size.height * 0.48f
        drawRect(ink, Offset(5.dp.toPx(), mid - stopH / 2f), Size(stopW, stopH))
        var x = 9.5.dp.toPx()
        val plateW = 4.dp.toPx()
        val gap = 2.dp.toPx()
        shown.forEach { w ->
            val ratio = (w / maxPlate).toFloat().coerceIn(0.32f, 1f)
            val h = size.height * (0.42f + 0.58f * ratio)
            drawRect(ink, Offset(x, mid - h / 2f), Size(plateW, h))
            x += plateW + gap
        }
    }
}
