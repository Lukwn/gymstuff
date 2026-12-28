package dev.appgym.ui.settings

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.data.repo.DriveCopy
import dev.appgym.data.repo.DriveError
import dev.appgym.data.repo.DriveException
import dev.appgym.data.repo.DriveState
import dev.appgym.data.repo.DriveStatus
import dev.appgym.domain.Fmt
import dev.appgym.domain.shouldWarnDrive
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.MenuItem
import dev.appgym.ui.components.OverflowMenu
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel

/** Lo que espera confirmación. */
private sealed interface DrivePending {
    data class Restore(val copy: DriveCopy) : DrivePending
    data class Delete(val copy: DriveCopy) : DrivePending
    data object Disconnect : DrivePending
}

@Composable
internal fun DriveScreen(onBack: () -> Unit) {
    val vm = appViewModel { DriveVm(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val free = vm.busy == null
    var pending by remember { mutableStateOf<DrivePending?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        vm.finishConnect(it.data)
    }

    LaunchedEffect(vm.consent) {
        val intent = vm.consent ?: return@LaunchedEffect
        vm.consent = null
        consent.launch(IntentSenderRequest.Builder(intent).build())
    }
    // lastOk cambia con cada copia subida.
    LaunchedEffect(state.connected, state.lastOk) { if (state.connected) vm.load() }
    BackHandler(enabled = !free) {}

    Screen("Google Drive", onBack = { if (free) onBack() }) { padding ->
        Column(Modifier.padding(padding)) {
            vm.busy?.let {
                Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text("$it…", style = MaterialTheme.typography.bodyMedium)
                    ProgressLine(Modifier.padding(top = 8.dp))
                }
            }
            LazyColumn {
                if (!state.connected) {
                    item {
                        BigTitle("Sin conectar", Modifier.padding(horizontal = Gutter).padding(top = 8.dp))
                        Text(
                            "Al terminar cada entreno se guarda una copia en la carpeta gymstuff de tu Drive. " +
                                "gymstuff solo ve los ficheros que crea ella. Si cambias de móvil, conéctalo para recuperar tus datos.",
                            Modifier.padding(horizontal = Gutter, vertical = 12.dp),
                        )
                        InkButton(
                            "Conectar con Google Drive",
                            { if (free) vm.connect() },
                            Modifier.fillMaxWidth().padding(horizontal = Gutter),
                        )
                    }
                } else {
                    item {
                        Warning(state, free, vm::connect)
                        Status(state)
                        InkButton(
                            "Subir copia ahora",
                            { if (free) vm.uploadNow() },
                            Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp),
                        )
                        SectionTitle("Copias en Drive")
                    }
                    val copies = vm.copies
                    val error = vm.listError
                    when {
                        error != null -> item {
                            val permission = (error as? DriveException)?.error == DriveError.PERMISSION
                            EmptyState(
                                Icons.Outlined.CloudOff,
                                "No se pudieron ver las copias",
                                error.message.orEmpty(),
                                action = if (permission) "Volver a conectar" else "Reintentar",
                                onAction = { if (permission) vm.connect() else vm.load() },
                            )
                        }
                        copies == null -> item { Loading(Modifier.padding(32.dp)) }
                        copies.isEmpty() -> item {
                            EmptyState(Icons.Outlined.CloudQueue, "Aún no hay copias", "Sube una ahora o termina un entreno.")
                        }
                        else -> items(copies, key = { it.id }) { copy ->
                            ListRow(
                                "${Fmt.day(copy.createdAt)} · ${Fmt.time(copy.createdAt)}",
                                Modifier.alpha(if (free) 1f else 0.5f),
                                detail = Formatter.formatShortFileSize(context, copy.size) + if (copy.manual) " · Manual" else "",
                                trailing = {
                                    if (free) OverflowMenu(
                                        listOf(
                                            MenuItem("Restaurar", Icons.Outlined.Restore) { pending = DrivePending.Restore(copy) },
                                            MenuItem("Borrar", Icons.Outlined.Delete, danger = true) { pending = DrivePending.Delete(copy) },
                                        )
                                    )
                                },
                            )
                        }
                    }
                    item {
                        ListRow(
                            "Desconectar",
                            Modifier.alpha(if (free) 1f else 0.5f),
                            onClick = if (free) ({ pending = DrivePending.Disconnect }) else null,
                        )
                    }
                }
            }
        }
    }

    val close = { pending = null }
    when (val p = pending) {
        null -> Unit
        is DrivePending.Restore -> RestoreDialog(close) { vm.restore(p.copy) }
        is DrivePending.Delete -> ConfirmDialog("Borrar copia", "Se moverá a la papelera de tu Drive.", "Borrar", close) {
            vm.delete(p.copy)
        }
        DrivePending.Disconnect -> ConfirmDialog(
            "Desconectar",
            "Dejarán de subirse copias. Las que ya hay se quedan en tu Drive. " +
                "El permiso se quita desde tu cuenta de Google, en Conexiones con aplicaciones de terceros.",
            "Desconectar",
            close,
            vm::disconnect,
        )
    }
    vm.incomplete?.let { prepared ->
        val count = prepared.missing
        AppDialog(
            onDismissRequest = vm::discardIncomplete,
            title = "Faltan fotos",
            text = { Text(if (count == 1) "Falta 1 foto en Drive. El resto de la copia está completo." else "Faltan $count fotos en Drive. El resto de la copia está completo.") },
            confirmButton = {
                TextButton(vm::restoreIncomplete) {
                    Text(if (count == 1) "Restaurar sin ella" else "Restaurar sin ellas", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(vm::discardIncomplete) { Text("Cancelar") } },
        )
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

/** Solo cuando hay que hacer algo o llevan varios entrenos sin copia. */
@Composable
private fun Warning(state: DriveState, free: Boolean, onReconnect: () -> Unit) {
    val failed = state.status == DriveStatus.FAILED
    val late = shouldWarnDrive(state.missed) && state.status != DriveStatus.DONE
    if (!failed && !late) return
    Panel(Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Text(
            if (late) "Llevas ${state.missed} entrenos sin copia en Drive" else "No se pudo subir la copia",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            state.error?.message ?: "Aún no ha habido conexión para subirla.",
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall,
        )
        if (state.error == DriveError.PERMISSION) TextButton(
            onReconnect,
            enabled = free,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
        ) { Text("Volver a conectar") }
    }
}

@Composable
private fun Status(state: DriveState) {
    val last = if (state.lastOk > 0) "Última copia: ${Fmt.day(state.lastOk)} · ${Fmt.time(state.lastOk)}" else null
    val offline = state.error == null || state.error == DriveError.OFFLINE
    val title = when {
        state.status == DriveStatus.UPLOADING -> "Subiendo copia"
        state.status == DriveStatus.PENDING -> "Copia pendiente"
        state.status == DriveStatus.FAILED -> "Copia sin subir"
        last != null && !shouldWarnDrive(state.missed) -> "Copia al día"
        else -> "Conectado"
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        BigTitle(title)
        if (last != null) Text(last, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        val details = listOfNotNull(
            if (state.status != DriveStatus.PENDING) null
            else if (offline) "Se subirá cuando haya conexión" else "Se reintentará sola",
            state.error?.takeIf { state.status == DriveStatus.PENDING && !offline }?.message,
            when (state.photosPending) {
                0 -> null
                1 -> "1 foto esperando wifi"
                else -> "${state.photosPending} fotos esperando wifi"
            },
            state.account,
        )
        details.forEach {
            Text(
                it,
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
