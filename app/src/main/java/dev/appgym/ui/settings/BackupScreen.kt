package dev.appgym.ui.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.app
import dev.appgym.data.repo.Backup
import dev.appgym.data.repo.DriveState
import dev.appgym.data.repo.DriveStatus
import dev.appgym.data.repo.ImportPhase
import dev.appgym.data.repo.ImportProgress
import dev.appgym.domain.Fmt
import dev.appgym.domain.shouldWarnDrive
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkAccent
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.Subscreen
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.theme.gym
import dev.appgym.ui.workout.KeepScreenOn
import java.time.LocalDate

/** Lo que espera confirmación antes de tocar datos. */
private sealed interface Pending {
    data class Restore(val backup: Backup) : Pending
    data class RestoreFile(val uri: Uri) : Pending
    data class Delete(val backup: Backup) : Pending
}

@Composable
internal fun BackupScreen(onBack: () -> Unit, onExport: (ai: Boolean) -> Unit, onDrive: () -> Unit) {
    val vm = appViewModel { BackupVm(it) }
    val context = LocalContext.current
    val drive by context.app.drive.state.collectAsStateWithLifecycle()
    val free = vm.busy == null
    var pending by remember { mutableStateOf<Pending?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(vm::saveTo)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { pending = Pending.RestoreFile(it) }
    }
    val gymUp = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importGymUp(uris)
    }

    LaunchedEffect(vm.share) {
        val request = vm.share ?: return@LaunchedEffect
        vm.share = null
        if (!context.share(request)) vm.message = Message("No se puede compartir", "No hay ninguna app que acepte este fichero.")
    }
    BackHandler(enabled = !free) {}
    KeepScreenOn(vm.gymUp != null)

    Subscreen(
        vm.summary,
        onClose = { vm.summary = null },
        content = { summary -> ImportSummaryScreen(summary) { vm.summary = null } },
    ) {
        Screen("Copias e importación", onBack = { if (free) onBack() }) { padding ->
            Column(Modifier.padding(padding)) {
                val importing = vm.gymUp
                if (importing != null) {
                    ImportBar(importing, vm.cancelling, vm::cancelImport)
                } else vm.busy?.let {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                        Text("$it…", style = MaterialTheme.typography.bodyMedium)
                        ProgressLine(Modifier.padding(top = 8.dp))
                    }
                }
                LazyColumn {
                    item {
                        InkButton(
                            "Crear copia",
                            vm::create,
                            Modifier.fillMaxWidth().padding(horizontal = Gutter).padding(top = 8.dp, bottom = 16.dp),
                            enabled = free,
                        )
                        Rule()
                        Action("Google Drive", driveSummary(drive), free, onDrive)
                        Action("Guardar en un fichero", "En la carpeta o la nube que elijas", free) {
                            save.launch("gymstuff-${LocalDate.now()}.zip")
                        }
                        Action("Restaurar desde un fichero", "Sustituye todos los datos", free) {
                            open.launch(arrayOf("*/*"))
                        }
                        SectionTitle("Copias en este móvil")
                    }
                    val backups = vm.backups
                    when {
                        backups == null -> item { Loading(Modifier.padding(32.dp)) }
                        backups.isEmpty() -> item {
                            EmptyState(Icons.Outlined.Inventory2, "Aún no hay copias", "Crea una y guárdala también fuera del móvil.")
                        }
                        else -> items(backups, key = { it.file.name }) { backup ->
                            val date = "${Fmt.day(backup.date)} · ${Fmt.time(backup.date)}"
                            ListRow(
                                date,
                                Modifier.alpha(if (free) 1f else 0.5f),
                                detail = Formatter.formatShortFileSize(context, backup.size) + if (backup.isAuto) " · Automática" else "",
                                trailing = {
                                    if (free) OverflowMenu(
                                        listOf(
                                            MenuItem("Restaurar", Icons.Outlined.Restore) { pending = Pending.Restore(backup) },
                                            MenuItem("Compartir", Icons.Outlined.Share) { vm.share(backup) },
                                            MenuItem("Borrar", Icons.Outlined.Delete, danger = true) { pending = Pending.Delete(backup) },
                                        )
                                    )
                                },
                            )
                        }
                    }
                    item {
                        SectionTitle("Exportar e importar")
                        Action("Exportar historial", "Excel, CSV, JSON, página web o Markdown", free) {
                            onExport(false)
                        }
                        Action("Compartir con IA", "Un resumen para el chat que uses", free) {
                            onExport(true)
                        }
                        Action("Importar de GymUp", "Cada copia lleva todo tu historial: suele bastar la más reciente", free) {
                            gymUp.launch(arrayOf("*/*"))
                        }
                    }
                }
            }
        }
    }

    val close = { pending = null }
    when (val p = pending) {
        null -> Unit
        is Pending.Restore -> RestoreDialog(close) { vm.restore(p.backup) }
        is Pending.RestoreFile -> RestoreDialog(close) { vm.restore(p.uri) }
        is Pending.Delete -> ConfirmDialog("Borrar copia", "Se eliminará del móvil y no se puede deshacer.", "Borrar", close) {
            vm.delete(p.backup)
        }
    }
    vm.message?.let { message ->
        val dismiss = { vm.message = null; message.onDismiss() }
        AppDialog(
            onDismissRequest = dismiss,
            title = message.title,
            text = { Text(message.text) },
            confirmButton = { TextButton(dismiss) { Text("Entendido") } },
        )
    }
}

@Composable
private fun ImportBar(progress: ImportProgress, cancelling: Boolean, onCancel: () -> Unit) {
    val several = progress.total > 1
    val downloading = progress.phase != ImportPhase.IMPORTING
    val label = when {
        cancelling -> "Cancelando"
        several && progress.phase == ImportPhase.PREPARING -> "Ordenando copias por fecha: ${progress.index} de ${progress.total}"
        several -> "${if (downloading) "Descargando" else "Importando"} copia ${progress.index} de ${progress.total}"
        downloading -> "Descargando copia de GymUp"
        else -> "Importando de GymUp"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text("$label…", style = MaterialTheme.typography.bodyMedium)
            val bar = Modifier.padding(vertical = 8.dp)
            if (several) {
                ProgressLine(bar, (progress.index - 1f) / progress.total)
                Text("${progress.workouts} entrenos nuevos · Deja la app abierta", style = MaterialTheme.typography.bodySmall)
            } else {
                ProgressLine(bar)
            }
        }
        InkAccent { TextButton(onCancel, Modifier.padding(start = 8.dp), enabled = !cancelling) { Text("Cancelar") } }
    }
}

/** Barra de progreso recta; [fraction] null = sin saber cuánto queda. */
@Composable
internal fun ProgressLine(modifier: Modifier = Modifier, fraction: Float? = null) {
    val bar = modifier.fillMaxWidth()
    val color = MaterialTheme.gym.data
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    if (fraction == null) LinearProgressIndicator(bar, color, track, StrokeCap.Butt, gapSize = 0.dp)
    else LinearProgressIndicator({ fraction }, bar, color, track, StrokeCap.Butt, gapSize = 0.dp, drawStopIndicator = {})
}

private fun driveSummary(state: DriveState): String = when {
    !state.connected -> "Sin conectar · Copia sola al terminar cada entreno"
    state.status == DriveStatus.FAILED || shouldWarnDrive(state.missed) -> "Hay que revisarlo"
    state.status == DriveStatus.UPLOADING -> "Subiendo copia"
    state.status == DriveStatus.PENDING -> "Copia pendiente de subir"
    state.lastOk > 0 -> "Última copia: ${Fmt.day(state.lastOk)} · ${Fmt.time(state.lastOk)}"
    else -> "Conectado"
}

@Composable
internal fun RestoreDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    ConfirmDialog(
        "Restaurar copia",
        "Se sustituirán todos tus datos (entrenos, rutinas, medidas, notas y fotos) por los de la copia. " +
            "Antes se guarda una copia de lo actual y la app se reinicia.",
        "Sustituir datos",
        onDismiss,
        onConfirm,
    )
}

@Composable
private fun Action(title: String, detail: String, enabled: Boolean, onClick: () -> Unit) {
    ListRow(
        title,
        Modifier.alpha(if (enabled) 1f else 0.5f),
        detail = detail,
        trailing = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) },
        onClick = if (enabled) onClick else null,
    )
}

internal fun Context.share(request: ShareRequest): Boolean {
    val uri = FileProvider.getUriForFile(this, "$packageName.files", request.file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(request.mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(request.file.name, uri)
    return try {
        startActivity(Intent.createChooser(send, "Compartir"))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
