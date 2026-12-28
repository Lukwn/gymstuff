package dev.appgym.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.appgym.data.repo.ImportSummary
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Stat
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.ruleTop

private const val MAX_FAILED = 10

@Composable
internal fun ImportSummaryScreen(summary: ImportSummary, onDone: () -> Unit) {
    Screen(
        "",
        onBack = onDone,
        bottomBar = {
            InkButton(
                "Hecho", onDone,
                Modifier.fillMaxWidth().ruleTop(MaterialTheme.colorScheme.outlineVariant)
                    .navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
            )
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                Column(Modifier.padding(horizontal = Gutter).padding(bottom = 18.dp)) {
                    BigTitle(if (summary.cancelled) "Importación cancelada" else "Importación terminada", maxHeight = 150.dp)
                    Text(
                        if (summary.files == 1) "1 copia importada" else "${summary.files} copias importadas",
                        Modifier.padding(top = 14.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            if (summary.failed.isNotEmpty()) item {
                SectionTitle("No se han podido importar (${summary.failed.size})")
                summary.failed.take(MAX_FAILED).forEach { Line(it) }
                val more = summary.failed.size - MAX_FAILED
                if (more > 0) Line("y $more más")
            }
            item {
                Counts(
                    listOf(
                        "Entrenos" to summary.workouts,
                        "Series" to summary.sets,
                        "Rutinas" to summary.programs,
                        "Medidas" to summary.measures,
                        "Notas" to summary.notes,
                        "Objetivos" to summary.goals,
                        "Ejercicios nuevos" to summary.newExercises,
                    )
                )
            }
            if (summary.existing > 0) item {
                ListRow(
                    "Ya estaban",
                    detail = "Repetidos o importados antes; no se han duplicado",
                    trailing = { Text(summary.existing.toString(), style = MaterialTheme.typography.headlineSmall) },
                )
            }
            if (summary.grouped > 0) item {
                ListRow(
                    "Series agrupadas",
                    detail = "Entrenos que ya estaban y ahora tienen sus grupos",
                    trailing = { Text(summary.grouped.toString(), style = MaterialTheme.typography.headlineSmall) },
                )
            }
            if (summary.skipped > 0) item {
                SectionTitle("Omitido (${summary.skipped})")
                summary.reasons.forEach { Line(it) }
            }
        }
    }
}

@Composable
private fun Line(text: String) {
    Text(text, Modifier.padding(horizontal = Gutter, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium)
}

/** Rejilla de dos columnas separada por filetes. */
@Composable
private fun Counts(counts: List<Pair<String, Int>>) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.ruleBottom(line)) {
        counts.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().ruleTop(line)) {
                pair.forEachIndexed { i, (label, count) ->
                    val divider = if (i == 0) Modifier else Modifier.drawBehind { drawRect(line, size = Size(1.dp.toPx(), size.height)) }
                    Box(Modifier.weight(1f).then(divider).padding(horizontal = Gutter, vertical = 12.dp)) {
                        Stat(count.toString(), label, Modifier.semantics(mergeDescendants = true) {})
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
