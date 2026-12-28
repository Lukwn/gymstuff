package dev.appgym.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.appgym.App
import dev.appgym.BuildConfig
import dev.appgym.data.repo.InstallState
import dev.appgym.data.repo.Release
import dev.appgym.data.repo.UserError
import dev.appgym.domain.NoteBlock
import dev.appgym.domain.NoteKind
import dev.appgym.domain.parseNotes
import dev.appgym.ui.components.AccentZone
import dev.appgym.ui.components.BigNumber
import dev.appgym.ui.components.BigTitle
import dev.appgym.ui.components.GhostButton
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.ruleTop
import dev.appgym.ui.theme.gym
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private sealed interface UpdateState {
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val bytes: Long = 0) : UpdateState
    data class Ready(val version: String, val file: File) : UpdateState

    /** [release] null = reintentar la búsqueda; si no, la descarga. */
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

private class UpdateVm(app: App) : ViewModel() {
    private val repo = app.updates
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Checking)
    val state = _state.asStateFlow()
    private var job: Job? = null
    val install = repo.installer.state

    /** La pantalla está delante: solo entonces se instala sin que lo pidan. */
    var foreground = false

    init {
        repo.installer.forgetFailure()
        job = viewModelScope.launch {
            val pending = try {
                repo.pending()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (pending != null) _state.value = UpdateState.Ready(pending.version, pending.file) else check()
        }
    }

    fun search() {
        job?.cancel()
        _state.value = UpdateState.Checking
        job = viewModelScope.launch { check() }
    }

    fun download(release: Release) {
        job?.cancel()
        repo.installer.forgetFailure()
        _state.value = UpdateState.Downloading(release)
        job = viewModelScope.launch {
            val file = try {
                repo.download(release) { bytes ->
                    _state.update { if (it is UpdateState.Downloading) it.copy(bytes = bytes) else it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = (e as? UserError)?.message ?: "No se ha podido descargar la actualización."
                _state.value = UpdateState.Failed(message, release)
                return@launch
            }
            _state.value = UpdateState.Ready(release.version, file)
            if (foreground && repo.canInstall()) repo.installer.install(file)
        }
    }

    fun cancel(release: Release) {
        job?.cancel()
        _state.value = UpdateState.Available(release)
    }

    fun install(file: File) {
        if (!file.isFile) return search()
        job?.cancel()
        job = viewModelScope.launch { repo.installer.install(file) }
    }

    fun cancelInstall() {
        job?.cancel()
        repo.installer.cancel()
    }

    fun confirmOpened(opened: Boolean) = repo.installer.confirmOpened(opened)

    fun canInstall() = repo.canInstall()

    fun permissionIntent() = repo.permissionIntent()

    private suspend fun check() {
        _state.value = try {
            val release = repo.latest()
            if (repo.isNewer(release)) UpdateState.Available(release) else UpdateState.UpToDate
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            UpdateState.Failed((e as? UserError)?.message ?: "No se ha podido buscar una versión nueva.")
        }
    }
}

@Composable
internal fun UpdateScreen(onBack: () -> Unit) {
    val vm = appViewModel { UpdateVm(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val install by vm.install.collectAsStateWithLifecycle()
    val installing = state is UpdateState.Ready && (install is InstallState.Working || install is InstallState.Confirm)
    val context = LocalContext.current
    var canInstall by remember { mutableStateOf(true) }
    var intentError by remember { mutableStateOf<String?>(null) }

    LifecycleResumeEffect(Unit) {
        vm.foreground = true
        canInstall = vm.canInstall()
        onPauseOrDispose { vm.foreground = false }
    }

    // Solo con la app delante: Android no deja abrir la confirmación desde atrás.
    LifecycleResumeEffect(install) {
        (install as? InstallState.Confirm)?.let {
            val opened = try {
                context.startActivity(it.screen)
                true
            } catch (e: ActivityNotFoundException) {
                false
            } catch (e: SecurityException) {
                false
            }
            vm.confirmOpened(opened)
        }
        onPauseOrDispose {}
    }

    fun open(intent: Intent, error: String) {
        intentError = try {
            context.startActivity(intent)
            null
        } catch (e: ActivityNotFoundException) {
            error
        }
    }

    Screen(
        "Actualizar",
        onBack,
        bottomBar = if (state is UpdateState.Checking) null else {
            {
                Column(
                    Modifier.fillMaxWidth().ruleTop(MaterialTheme.colorScheme.outlineVariant)
                        .navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val wide = Modifier.fillMaxWidth()
                    when (val s = state) {
                        UpdateState.Checking -> {}
                        UpdateState.UpToDate -> GhostButton("Buscar otra vez", vm::search, wide)
                        is UpdateState.Available -> InkButton("Actualizar", { vm.download(s.release) }, wide)
                        is UpdateState.Downloading -> {
                            DownloadProgress(s.bytes, s.release.size)
                            GhostButton("Cancelar", { vm.cancel(s.release) }, wide)
                        }
                        is UpdateState.Ready -> if (installing) {
                            GhostButton("Cancelar", vm::cancelInstall, wide)
                        } else {
                            if (canInstall) InkButton("Instalar", { vm.install(s.file) }, wide)
                            else InkButton("Permitir", { open(vm.permissionIntent(), "No se han podido abrir los ajustes.") }, wide)
                            GhostButton("Buscar otra vez", vm::search, wide)
                        }
                        is UpdateState.Failed -> InkButton(
                            "Reintentar",
                            { if (s.release != null) vm.download(s.release) else vm.search() },
                            wide,
                        )
                    }
                }
            }
        },
    ) { padding ->
        val release = when (val s = state) {
            is UpdateState.Available -> s.release
            is UpdateState.Downloading -> s.release
            else -> null
        }
        val notes = remember(release) { release?.let { parseNotes(it.notes) }.orEmpty() }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = padding) {
            item { Header(state, install, canInstall, context) }
            when (val s = state) {
                is UpdateState.Failed -> item { Message(s.message) }
                is UpdateState.Ready -> {
                    if (!canInstall) item {
                        Message("Para instalar la actualización, Android pide que permitas a gymstuff instalar apps.")
                    }
                    (install as? InstallState.Failed)?.let { item { Message(it.message) } }
                    intentError?.let { item { Message(it) } }
                }
                else -> {}
            }
            val installable = state is UpdateState.Available || state is UpdateState.Downloading || state is UpdateState.Ready
            if (canInstall && installable) item {
                Message(
                    "Al instalarse, gymstuff se cierra. Si no se vuelve a abrir sola, ábrela tú: " +
                        "el entreno en marcha y el descanso se conservan.",
                    announce = false,
                )
            }
            if (notes.isNotEmpty()) {
                item { SectionTitle("Novedades") }
                items(notes) { Note(it) }
            }
        }
    }
}

/** Con una versión lista para coger, la cifra en la zona de color; en el resto de estados, qué está pasando. */
@Composable
private fun Header(state: UpdateState, install: InstallState, canInstall: Boolean, context: Context) {
    val installed = BuildConfig.VERSION_NAME
    val newVersion = when (state) {
        is UpdateState.Available -> state.release.version
        is UpdateState.Ready -> state.version
        is UpdateState.Downloading -> state.release.version
        is UpdateState.Failed -> state.release?.version
        UpdateState.Checking, UpdateState.UpToDate -> null
    }
    val installing = install is InstallState.Working || install is InstallState.Confirm
    val title = when (state) {
        UpdateState.Checking -> "Buscando"
        UpdateState.UpToDate -> "Al día"
        is UpdateState.Available -> null
        is UpdateState.Downloading -> "Descargando"
        is UpdateState.Ready -> when {
            installing -> "Instalando"
            !canInstall -> "Falta un permiso"
            install is InstallState.Failed -> "No se ha instalado"
            else -> null
        }
        is UpdateState.Failed -> if (state.release == null) "No se ha podido comprobar" else "No se ha podido descargar"
    }
    val status = when (state) {
        UpdateState.Checking -> "Versión instalada $installed"
        UpdateState.UpToDate -> "Tienes la última versión · $installed"
        is UpdateState.Available -> "Versión nueva · tienes la $installed · ${Formatter.formatShortFileSize(context, state.release.size)}"
        is UpdateState.Ready -> if (title == null) "Versión nueva · tienes la $installed · Descargada"
            else "Versión nueva $newVersion · tienes la $installed"
        else -> if (newVersion != null) "Versión nueva $newVersion · tienes la $installed" else "Versión instalada $installed"
    }
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    if (title == null && newVersion != null) AccentZone(Modifier.padding(top = 6.dp)) {
        BigNumber(newVersion)
        Text(status, live.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
    } else Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp)) {
        BigTitle(title.orEmpty(), live.semantics(mergeDescendants = true) {})
        Text(status, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun DownloadProgress(bytes: Long, total: Long) {
    val context = LocalContext.current
    val fraction = (bytes.toFloat() / total).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
    ) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MaterialTheme.gym.data))
    }
    Text(
        "${Formatter.formatShortFileSize(context, bytes)} de ${Formatter.formatShortFileSize(context, total)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Message(text: String, announce: Boolean = true) {
    Text(
        text,
        Modifier.padding(horizontal = Gutter, vertical = 12.dp)
            .semantics { if (announce) liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun Note(block: NoteBlock) {
    val text = buildAnnotatedString {
        block.spans.forEach { span ->
            if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(span.text) } else append(span.text)
        }
    }
    val modifier = Modifier.padding(horizontal = Gutter, vertical = 4.dp)
    when (block.kind) {
        NoteKind.HEADING -> Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        NoteKind.PARAGRAPH -> Text(text, modifier, style = MaterialTheme.typography.bodyMedium)
        NoteKind.BULLET -> Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("•", style = MaterialTheme.typography.bodyMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
