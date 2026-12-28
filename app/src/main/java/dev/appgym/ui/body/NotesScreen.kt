package dev.appgym.ui.body

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.db.Note
import dev.appgym.domain.Fmt
import dev.appgym.ui.components.ConfirmDialog
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.NoteRoute
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private class NotesVm(app: App) : ViewModel() {
    val notes = app.db.body().notes().state(null)
}

@Composable
fun NotesScreen(nav: NavController) {
    val vm = appViewModel { NotesVm(it) }
    val notes by vm.notes.collectAsStateWithLifecycle()
    val all = notes
    Screen(
        "Notas",
        onBack = { nav.popBackStack() },
        bottomBar = if (all.isNullOrEmpty()) null else ({
            InkButton(
                "Nueva nota", { nav.navigate(NoteRoute()) },
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
            )
        }),
    ) { padding ->
        if (all == null) return@Screen Loading(Modifier.padding(padding))
        val (pinned, others) = all.partition { it.isPinned }
        LazyColumn(contentPadding = padding) {
            if (all.isEmpty()) item {
                EmptyState(
                    Icons.AutoMirrored.Outlined.Notes, "Sin notas",
                    "Guarda aquí ideas, ajustes de máquinas o cómo te has sentido.",
                    action = "Nueva nota", onAction = { nav.navigate(NoteRoute()) },
                )
            }
            if (pinned.isNotEmpty()) item { SectionTitle("Fijadas") }
            items(pinned, key = { it.id }) { NoteCard(it) { nav.navigate(NoteRoute(it.id)) } }
            if (pinned.isNotEmpty() && others.isNotEmpty()) item { SectionTitle("Otras") }
            items(others, key = { it.id }) { NoteCard(it) { nav.navigate(NoteRoute(it.id)) } }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun NoteCard(note: Note, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).ruleBottom(colors.outlineVariant, Gutter)
            .padding(horizontal = Gutter, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                note.title, Modifier.weight(1f).alignByBaseline(),
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(Fmt.day(note.updatedAt), Modifier.alignByBaseline(), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        if (note.text.isNotBlank()) Text(
            note.text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

private class NoteVm(private val app: App, id: Long) : ViewModel() {
    private val lock = Mutex()
    private var saved = Note()
    private var removed = false

    var loaded by mutableStateOf(false)
        private set
    var title by mutableStateOf("")
    var text by mutableStateOf("")
    var pinned by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            if (id != 0L) app.db.body().note(id)?.let {
                saved = it
                title = it.title
                text = it.text
                pinned = it.isPinned
            }
            loaded = true
        }
    }

    /** Guarda si hay cambios. Una nota vacía no se guarda. */
    fun save() {
        if (!loaded || (title.isBlank() && text.isBlank())) return
        val newTitle = title
        val newText = text
        val newPinned = pinned
        app.scope.launch {
            lock.withLock {
                val edited = newTitle != saved.title || newText != saved.text
                if (removed || (!edited && newPinned == saved.isPinned)) return@withLock
                val note = saved.copy(
                    title = newTitle,
                    text = newText,
                    isPinned = newPinned,
                    updatedAt = if (edited) System.currentTimeMillis() else saved.updatedAt,
                )
                val id = app.db.body().upsertNote(note)
                saved = if (note.id == 0L) note.copy(id = id) else note
            }
        }
    }

    fun togglePin() {
        pinned = !pinned
        save()
    }

    fun delete() {
        app.scope.launch {
            lock.withLock {
                removed = true
                if (saved.id != 0L) app.db.body().deleteNote(saved)
            }
        }
    }
}

@Composable
fun NoteScreen(nav: NavController, id: Long) {
    val vm = appViewModel { NoteVm(it, id) }
    var confirm by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.save() }
    DisposableEffect(vm) { onDispose { vm.save() } }

    Screen(
        if (id == 0L) "Nueva nota" else "Nota",
        onBack = { nav.popBackStack() },
        actions = {
            IconButton(vm::togglePin, enabled = vm.loaded) {
                Icon(
                    if (vm.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    if (vm.pinned) "Dejar de fijar" else "Fijar arriba",
                )
            }
            IconButton({ confirm = true }, enabled = vm.loaded) { Icon(Icons.Outlined.Delete, "Eliminar nota") }
        },
    ) { padding ->
        if (!vm.loaded) return@Screen Loading(Modifier.padding(padding))
        val colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = MaterialTheme.gym.ink,
        )
        val keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            TextField(
                vm.title, { vm.title = it }, Modifier.fillMaxWidth(),
                placeholder = { Text("Título", style = MaterialTheme.typography.headlineLarge) },
                textStyle = MaterialTheme.typography.headlineLarge,
                keyboardOptions = keyboard,
                colors = colors,
            )
            Rule(Modifier.padding(start = Gutter))
            TextField(
                vm.text, { vm.text = it }, Modifier.fillMaxWidth(),
                placeholder = { Text("Escribe aquí") },
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = keyboard,
                colors = colors,
                minLines = 12,
            )
        }
    }
    if (confirm) ConfirmDialog("Eliminar nota", "No se puede deshacer.", "Eliminar", { confirm = false }) {
        vm.delete()
        nav.popBackStack()
    }
}
