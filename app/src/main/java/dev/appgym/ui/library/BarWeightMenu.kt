package dev.appgym.ui.library

import androidx.compose.runtime.Composable
import dev.appgym.domain.Fmt
import dev.appgym.domain.PlateScene
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.emptyWeight

/** Lo que pesa sin discos; [onPick] recibe kg y null = lo de la ilustración. */
@Composable
internal fun BarWeightMenu(
    expanded: Boolean, onDismiss: () -> Unit, scene: PlateScene, unit: WeightUnit, onPick: (Double?) -> Unit,
) {
    val options = if (unit == WeightUnit.KG) listOf(0.0, 5.0, 7.5, 10.0, 15.0, 20.0, 25.0)
    else listOf(0.0, 15.0, 25.0, 35.0, 45.0, 55.0)
    OptionMenu(
        expanded, onDismiss, options,
        { if (it == 0.0) uncounted(scene) else "${Fmt.num(it)} ${unit.label}" },
        { picked -> onPick(picked?.let { Fmt.toKg(it, unit) }) },
        none = automaticBar(scene, unit),
    )
}

internal fun automaticBar(scene: PlateScene, unit: WeightUnit): String {
    val empty = emptyWeight(null, scene, unit)
    return "Automático (${if (empty == 0.0) uncounted(scene).replaceFirstChar(Char::lowercase) else "${Fmt.num(empty)} ${unit.label}"})"
}

/** Cuando lo apuntado son solo los discos. */
internal fun uncounted(scene: PlateScene): String = if (scene.bar) "No contarla" else "Solo los discos"
