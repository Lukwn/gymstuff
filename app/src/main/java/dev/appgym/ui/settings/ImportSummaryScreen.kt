package dev.appgym.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.appgym.data.repo.ImportSummary
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle

private const val MAX_FAILED = 10

@Composable
internal fun ImportSummaryScreen(summary: ImportSummary, onDone: () -> Unit) {
    Screen(
        if (summary.cancelled) "Importación cancelada" else "Importación terminada",
        onBack = onDone,
        subtitle = when {
            summary.cancelled -> if (summary.files == 1) "1 copia importada" else "${summary.files} copias importadas"
            summary.files > 1 -> "${summary.files} copias"
            else -> null
        },
        bottomBar = {
            Button(onDone, Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp)) {
                Text("Hecho")
            }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            if (summary.failed.isNotEmpty()) item {
                SectionTitle("No se han podido importar (${summary.failed.size})")
                summary.failed.take(MAX_FAILED).forEach { Line(it) }
                val more = summary.failed.size - MAX_FAILED
                if (more > 0) Line("y $more más")
            }
            item {
                val imported = listOf(
                    "Rutinas" to summary.programs,
                    "Entrenos" to summary.workouts,
                    "Series" to summary.sets,
                    "Medidas" to summary.measures,
                    "Notas" to summary.notes,
                    "Objetivos" to summary.goals,
                    "Ejercicios nuevos" to summary.newExercises,
                )
                SectionTitle("Importado")
                Panel {
                    imported.forEach { (label, count) -> Count(label, count) }
                }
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

@Composable
private fun Count(label: String, count: Int) {
    ListRow(label, trailing = { Text(count.toString(), style = MaterialTheme.typography.headlineSmall) })
}
