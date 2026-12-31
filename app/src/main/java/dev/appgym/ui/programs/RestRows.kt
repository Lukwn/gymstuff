package dev.appgym.ui.programs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.appgym.App
import dev.appgym.data.db.Exercise
import dev.appgym.data.db.Rests
import dev.appgym.data.repo.AppSettings
import dev.appgym.domain.Fmt
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.RestPickerDialog
import dev.appgym.ui.components.SwitchRow
import kotlinx.coroutines.launch

internal enum class RestKind(val label: String, val get: (Rests) -> Int?, val set: (Rests, Int?) -> Rests, val global: (AppSettings) -> Int) {
    WORK("Entre series", { it.work }, { r, v -> r.copy(work = v) }, { it.restWorkSec }),
    SIDES("Entre lados", { it.sides }, { r, v -> r.copy(sides = v) }, { it.restSidesSec }),
    WARMUP("Tras calentamiento", { it.warmup }, { r, v -> r.copy(warmup = v) }, { it.restWarmupSec }),
    AFTER("Al terminar el ejercicio", { it.afterExercise }, { r, v -> r.copy(afterExercise = v) }, { it.restAfterExerciseSec }),
}

@Composable
internal fun UnilateralRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow("Un lado cada vez", checked, "Un brazo o pierna y luego el otro: cuentan como una serie", onChange)
}

/** «Un lado cada vez» y los descansos de un ejercicio de rutina o de entreno. Van dentro de una columna. */
@Composable
internal fun RestRows(
    rests: Rests, settings: AppSettings, unilateral: Boolean, onUnilateral: (Boolean) -> Unit, onEdit: (RestKind) -> Unit,
) {
    UnilateralRow(unilateral, onUnilateral)
    RestKind.entries.forEach { kind ->
        val own = kind.get(rests)
        val seconds = Fmt.clock((own ?: kind.global(settings)).toLong())
        ListRow(
            kind.label,
            detail = if (own == null) "Global de Ajustes" else "Solo en este ejercicio",
            trailing = { Text(seconds, style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum")) },
            onClick = { onEdit(kind) },
        )
    }
}

/** Todos los descansos de un ejercicio; tocar uno abre su selector y al cerrarlo se vuelve aquí. */
@Composable
internal fun RestsDialog(
    app: App, rests: Rests, exercise: Exercise, settings: AppSettings, onDismiss: () -> Unit, onSave: (Rests) -> Unit,
) {
    var editing by remember { mutableStateOf<RestKind?>(null) }
    when (val kind = editing) {
        null -> AppDialog(
            onDismissRequest = onDismiss,
            title = "Descansos",
            confirmButton = { TextButton(onDismiss) { Text("Cerrar") } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    RestRows(
                        rests, settings, exercise.unilateral,
                        onUnilateral = { app.scope.launch { app.db.exercises().setUnilateral(exercise.id, it) } },
                        onEdit = { editing = it },
                    )
                }
            },
        )
        else -> RestPickerDialog(kind.label, kind.get(rests) ?: kind.global(settings), "Usar el global", { editing = null }) {
            onSave(kind.set(rests, it))
        }
    }
}
