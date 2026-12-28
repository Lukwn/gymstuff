package dev.appgym.ui.health

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Fmt
import dev.appgym.domain.WeightEntry
import dev.appgym.domain.WeightUnit
import dev.appgym.ui.components.ChartPoint
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkAccent
import dev.appgym.ui.components.LineChart
import dev.appgym.ui.components.ListRow
import java.time.LocalDate
import kotlin.math.abs

/** [entries] va del más reciente al más antiguo y no está vacío. */
@Composable
internal fun WeightPanel(entries: List<WeightEntry>, unit: WeightUnit) {
    val origin = entries.map { it.origin }.distinct().singleOrNull()
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter)) {
        if (entries.size > 1) {
            Text(change(entries.first(), entries.last(), unit), style = MaterialTheme.typography.titleSmall)
            LineChart(
                entries.map { ChartPoint(it.time, it.kg * unit.perKg) },
                "Peso",
                Modifier.padding(top = 12.dp),
                format = { "${Fmt.num(it, 1)} ${unit.label}" },
            )
        }
        if (origin != null) Text(
            "Origen: $origin",
            Modifier.padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun WeightRow(entry: WeightEntry, unit: WeightUnit, showOrigin: Boolean) {
    ListRow(
        Fmt.weight(entry.kg, unit),
        detail = "${Fmt.day(entry.time)} · ${Fmt.time(entry.time)}" + if (showOrigin) " · ${entry.origin}" else "",
    )
}

@Composable
internal fun ShowAll(count: Int, onClick: () -> Unit) {
    InkAccent { TextButton(onClick, Modifier.padding(horizontal = Gutter - 12.dp)) { Text("Ver todos ($count)") } }
}

/** "−1,8 kg desde el 3 abr", sin valorarlo. */
private fun change(latest: WeightEntry, first: WeightEntry, unit: WeightUnit): String {
    val since = Fmt.date(first.time, if (Fmt.localDate(first.time).year == LocalDate.now().year) "d MMM" else "d MMM yyyy")
    val diff = (latest.kg - first.kg) * unit.perKg
    val amount = Fmt.num(abs(diff), 1)
    if (amount == "0") return "Sin cambio desde el $since"
    return "${if (diff < 0) "−" else "+"}$amount ${unit.label} desde el $since"
}
