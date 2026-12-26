package dev.appgym.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.appgym.data.db.Exercise
import dev.appgym.domain.Fmt
import dev.appgym.domain.PlateLoad
import dev.appgym.domain.PlateScene
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.emptyWeight
import dev.appgym.domain.loadText
import dev.appgym.domain.perSideText
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Illustration
import dev.appgym.ui.components.rememberPlateLoad
import dev.appgym.ui.library.BarWeightMenu
import dev.appgym.ui.theme.SlantLeftShape
import dev.appgym.ui.theme.SlantRightShape
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.overlapSlantStart

private val height = 100.dp

/** La marca de [dev.appgym.ui.components.EditableBadge], en la otra esquina: la derecha se la lleva el corte. */
private val editCornerStart = GenericShape { size, _ ->
    moveTo(0f, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** El dibujo en grande y los discos del peso que se está escribiendo. [onBar] recibe lo que pesa sin discos, en kg. */
@Composable
internal fun PlateStrip(
    exercise: Exercise, illustration: String, scene: PlateScene, weightKg: Double?, unit: WeightUnit,
    onIllustration: () -> Unit, onBar: (Double?) -> Unit,
) {
    val gym = MaterialTheme.gym
    // Sin peso escrito se dibuja sin discos.
    val load = rememberPlateLoad(scene, weightKg ?: 0.0, exercise.barKg) ?: return
    Row(Modifier.fillMaxWidth().height(height)) {
        val label = "Cambiar ilustración de ${exercise.name}, ${scene.loadText(load)}"
        Box(
            Modifier.width(116.dp).fillMaxHeight().clip(SlantRightShape()).background(gym.obi)
                .clickable(role = Role.Button, onClick = onIllustration)
                .clearAndSetSemantics { contentDescription = label },
        ) {
            Illustration(
                // Algo más grande que la franja, para que el corte no se lleve los discos de la derecha.
                illustration, onObi = true, Modifier.align(Alignment.CenterStart).requiredSize(110.dp), small = false,
                weightKg = weightKg ?: 0.0, barKg = exercise.barKg,
            )
            Box(Modifier.align(Alignment.BottomStart).size(20.dp).clip(editCornerStart).background(gym.ink), Alignment.BottomStart) {
                Icon(Icons.Outlined.Edit, null, Modifier.padding(1.dp).size(9.dp), tint = gym.onInk)
            }
        }
        // El corte mide un cuarto del alto (25 dp): solapar 20 deja un surco de 5.
        Column(
            Modifier.weight(1f).fillMaxHeight().overlapSlantStart(20.dp).clip(SlantLeftShape()).background(gym.ink)
                .padding(start = 27.dp, end = Gutter, top = 4.dp),
        ) {
            val headline = MaterialTheme.typography.displayMedium
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.CenterStart) {
                Fitted(AnnotatedString(perSideText(load.perSide)), headline, gym.onInk, lines = 2)
            }
            val notes = listOfNotNull(
                "por lado".takeIf { scene.sides > 1 && load.perSide.isNotEmpty() },
                weightKg?.let { shortfall(load, scene, unit) },
            ).joinToString(" · ")
            BarLine(scene, exercise.barKg, unit, notes, onBar)
        }
    }
}

private fun shortfall(load: PlateLoad, scene: PlateScene, unit: WeightUnit): String? = when {
    load.below -> if (scene.bar) "Pesa menos que la barra" else "No llega al peso sin discos"
    !load.exact -> "faltan ${Fmt.num(load.missing)} ${unit.label}"
    else -> null
}

/** Las [notes] del peso y qué se está contando además de los discos; al tocarlo se cambia lo segundo. */
@Composable
private fun BarLine(scene: PlateScene, barKg: Double?, unit: WeightUnit, notes: String, onBar: (Double?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val empty = emptyWeight(barKg, scene, unit)
    val weight = "${Fmt.num(empty)} ${unit.label}"
    val text = when {
        empty == 0.0 -> if (scene.bar) "Sin contar la barra" else "Solo los discos"
        scene.bar -> "Barra de $weight incluida"
        else -> "$weight sin discos incluidos"
    }
    Row(
        Modifier.fillMaxWidth().height(48.dp).clickable(role = Role.Button, onClickLabel = "Cambiar") { open = true },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f, fill = false)) {
            // Un solo texto: con letra grande encogen las dos líneas a la vez.
            val lines = buildAnnotatedString {
                if (notes.isNotEmpty()) withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(notes + "\n") }
                append(text)
            }
            Fitted(lines, MaterialTheme.typography.labelLarge, MaterialTheme.gym.onInk, lines = 2)
            BarWeightMenu(open, { open = false }, scene, unit, onBar)
        }
        Icon(Icons.Outlined.ArrowDropDown, null, tint = MaterialTheme.gym.onInk)
    }
}

/** Encoge antes que cortarse, con letra del sistema grande o combinaciones largas. */
@Composable
private fun Fitted(text: AnnotatedString, style: TextStyle, color: Color, lines: Int = 1) {
    Text(
        text, style = style.copy(lineHeight = 1.1.em), color = color, maxLines = lines,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
    )
}
