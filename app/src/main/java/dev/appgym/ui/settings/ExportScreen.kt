package dev.appgym.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.App
import dev.appgym.data.export.DETAILED_WORKOUTS
import dev.appgym.data.export.ExportFormat
import dev.appgym.data.export.ExportOptions
import dev.appgym.data.export.HistoryExport
import dev.appgym.data.export.exportFileName
import dev.appgym.data.repo.UserError
import dev.appgym.domain.Fmt
import dev.appgym.domain.Period
import dev.appgym.domain.WorkoutStatus
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.SwitchRow
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.home.workoutsText
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private class ExportVm(private val app: App) : ViewModel() {
    val headers = app.db.workouts().headers().state(null)

    /** Qué se está haciendo; null = libre. */
    var busy by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<Message?>(null)
    var share by mutableStateOf<ShareRequest?>(null)

    fun share(options: ExportOptions) = run("Preparando el historial") {
        val file = HistoryExport(app).export(options)
        // Muchas apps de chat no declaran text/markdown.
        val mime = if (options.format == ExportFormat.MARKDOWN) "text/plain" else options.format.mime
        share = ShareRequest(file, mime)
    }

    fun save(options: ExportOptions, uri: Uri) = run("Guardando el historial") {
        HistoryExport(app).saveTo(options, uri)
        message = Message("Historial guardado", "Se ha guardado en el fichero elegido.")
    }

    fun copy(options: ExportOptions) = run("Copiando el historial") {
        val text = HistoryExport(app).text(options)
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Historial de entrenos", text))
        // Desde Android 13 el sistema ya avisa.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(app, "Texto copiado", Toast.LENGTH_SHORT).show()
    }

    /** En el ámbito de la app: la escritura acaba aunque se salga de la pantalla. */
    private fun run(label: String, block: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        app.scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ExportVm", label, e)
                message = Message(
                    "No se pudo completar",
                    (e as? UserError)?.message ?: "Algo ha fallado. Comprueba el espacio libre y vuelve a intentarlo.",
                )
            } finally {
                busy = null
            }
        }
    }
}

@Composable
internal fun ExportScreen(ai: Boolean, onBack: () -> Unit) {
    val vm = appViewModel { ExportVm(it) }
    val context = LocalContext.current
    val headers by vm.headers.collectAsStateWithLifecycle()

    // Guardadas: el selector de ficheros puede matar el proceso antes de devolver el destino.
    var format by rememberSaveable { mutableStateOf(if (ai) ExportFormat.MARKDOWN else ExportFormat.XLSX) }
    var period by rememberSaveable { mutableStateOf(if (ai) Period.QUARTER else Period.ALL) }
    var workoutNotes by rememberSaveable { mutableStateOf(false) }
    var measures by rememberSaveable { mutableStateOf(false) }
    var notes by rememberSaveable { mutableStateOf(false) }
    fun options() = ExportOptions(format, period, workoutNotes, measures, notes)

    val count = remember(headers, period) {
        val from = period.range(LocalDate.now())?.let { Fmt.startOfDay(it.from) } ?: Long.MIN_VALUE
        headers?.count { it.status != WorkoutStatus.PLANNED && it.startedAt >= from }
    }
    val enabled = vm.busy == null && count != null && count > 0

    val contract = remember(format) { ActivityResultContracts.CreateDocument(format.mime) }
    val save = rememberLauncherForActivityResult(contract) { uri ->
        uri?.let { vm.save(options(), it) }
    }

    LaunchedEffect(vm.share) {
        val request = vm.share ?: return@LaunchedEffect
        vm.share = null
        if (!context.share(request)) vm.message = Message("No se puede compartir", "No hay ninguna app que acepte este fichero.")
    }

    Screen(
        if (ai) "Compartir con IA" else "Exportar historial",
        onBack = onBack,
        bottomBar = {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                vm.busy?.let {
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                        Text("$it…", style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                }
                Button({ vm.share(options()) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled) { Text("Compartir") }
                val markdown = format == ExportFormat.MARKDOWN
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        { save.launch(exportFileName(format, LocalDate.now())) },
                        Modifier.weight(1f).heightIn(min = 48.dp),
                        enabled = enabled,
                    ) { Text(if (markdown) "Guardar" else "Guardar en un fichero") }
                    if (markdown) OutlinedButton(
                        { vm.copy(options()) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = enabled,
                    ) { Text("Copiar texto") }
                }
            }
        },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            if (ai) item {
                Text(
                    "Un resumen de tus entrenos con lo que una IA necesita para entenderlos. " +
                        "Nada sale del móvil hasta que lo compartas.",
                    Modifier.padding(horizontal = Gutter, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                item { SectionTitle("Formato") }
                items(ExportFormat.entries) { option ->
                    val selected = option == format
                    ListRow(
                        option.label,
                        Modifier.selectable(selected, role = Role.RadioButton) { format = option },
                        detail = option.detail,
                        trailing = { RadioButton(selected, null) },
                    )
                }
            }
            item {
                SectionTitle("Periodo")
                ChipRow(Period.entries, { it == period }, { it.label }, { period = it })
                if (count != null) {
                    val text = if (count == 0) "No hay entrenos en este periodo" else workoutsText(count)
                    Hint(text)
                    if (format == ExportFormat.MARKDOWN && count > DETAILED_WORKOUTS) {
                        Hint("Se detallan los $DETAILED_WORKOUTS más recientes; el resto va resumido.")
                    }
                }
            }
            item {
                SectionTitle("Incluir también")
                SwitchRow("Notas de los entrenos", workoutNotes, "De entrenos, ejercicios y series") { workoutNotes = it }
                if (format != ExportFormat.CSV) {
                    SwitchRow("Medidas corporales", measures, "Peso, grasa y contornos") { measures = it }
                    SwitchRow("Notas personales", notes, "Las de la sección Notas") { notes = it }
                }
            }
        }
    }

    vm.message?.let { message ->
        val dismiss = { vm.message = null }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(message.title) },
            text = { Text(message.text) },
            confirmButton = { TextButton(dismiss) { Text("Entendido") } },
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = Gutter, vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
