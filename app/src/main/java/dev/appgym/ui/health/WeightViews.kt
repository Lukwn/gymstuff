package dev.appgym.ui.health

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
import dev.appgym.ui.components.LineChart
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Panel
import java.time.LocalDate
import kotlin.math.abs

/** [entries] va del más reciente al más antiguo y no está vacío. */
@Composable
internal fun WeightPanel(entries: List<WeightEntry>, unit: WeightUnit) {
    val colors = MaterialTheme.colorScheme
    val latest = entries.first()
    val origin = entries.map { it.origin }.distinct().singleOrNull()
    Panel {
        Text(Fmt.weight(latest.kg, unit), style = MaterialTheme.typography.displayMedium)
        Text(Fmt.day(latest.time), style = MaterialTheme.typography.bodyMedium)
        if (entries.size > 1) {
            Text(change(latest, entries.last(), unit), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.headlineSmall)
            LineChart(
                entries.map { ChartPoint(it.time, it.kg * unit.perKg) },
                "Peso",
                Modifier.padding(top = 16.dp),
                format = { "${Fmt.num(it, 1)} ${unit.label}" },
            )
        }
        if (origin != null) Text(
            "Origen: $origin",
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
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
    TextButton(onClick, Modifier.padding(horizontal = Gutter - 12.dp)) { Text("Ver todos ($count)") }
}

/** "−1,8 kg desde el 3 abr", sin valorarlo. */
private fun change(latest: WeightEntry, first: WeightEntry, unit: WeightUnit): String {
    val since = Fmt.date(first.time, if (Fmt.localDate(first.time).year == LocalDate.now().year) "d MMM" else "d MMM yyyy")
    val diff = (latest.kg - first.kg) * unit.perKg
    val amount = Fmt.num(abs(diff), 1)
    if (amount == "0") return "Sin cambio desde el $since"
    return "${if (diff < 0) "−" else "+"}$amount ${unit.label} desde el $since"
}
