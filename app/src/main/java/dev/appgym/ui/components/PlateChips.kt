package dev.appgym.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Fmt
import dev.appgym.domain.WeightUnit
import dev.appgym.domain.plateSizes

/** Qué discos hay; se marcan varios. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlateChips(unit: WeightUnit, selected: List<Double>, onToggle: (Double) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        plateSizes(unit).forEach { size ->
            FilterChip(size in selected, { onToggle(size) }, { Text("${Fmt.num(size)} ${unit.label}") })
        }
    }
}
