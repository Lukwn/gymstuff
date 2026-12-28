package dev.appgym.ui.programs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.appgym.App
import dev.appgym.data.repo.ProgramRepo
import dev.appgym.domain.ProgramGoal
import dev.appgym.ui.components.ChipRow
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.appFieldColors
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.components.state
import dev.appgym.ui.nav.ProgramEditRoute
import dev.appgym.ui.nav.ProgramRoute
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private class ProgramEditVm(val app: App, id: Long) : ViewModel() {
    val repo = ProgramRepo(app)
    val program = (if (id == 0L) flowOf(null) else app.db.programs().observe(id)).state(null)
}

@Composable
internal fun ProgramEditScreen(nav: NavController, id: Long) {
    val vm = appViewModel { ProgramEditVm(it, id) }
    val full by vm.program.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val creating = id == 0L

    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableStateOf(ProgramGoal.HYPERTROPHY) }
    var loaded by rememberSaveable { mutableStateOf(creating) }
    var saving by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(full) {
        val program = full?.program ?: return@LaunchedEffect
        if (!loaded) {
            name = program.name
            description = program.description
            goal = program.goal
            loaded = true
        }
    }

    fun save() {
        saving = true
        val title = name.trim()
        val text = description.trim()
        scope.launch {
            if (creating) {
                val newId = vm.repo.create(title, text, goal)
                nav.navigate(ProgramRoute(newId)) { popUpTo<ProgramEditRoute> { inclusive = true } }
            } else {
                full?.program?.let { vm.app.db.programs().upsert(it.copy(name = title, description = text, goal = goal)) }
                nav.popBackStack()
            }
        }
    }

    Screen(
        if (creating) "Nueva rutina" else "Editar rutina",
        onBack = { nav.popBackStack() },
        bottomBar = {
            InkButton(
                if (creating) "Crear rutina" else "Guardar rutina",
                ::save,
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
                enabled = loaded && !saving && name.isNotBlank(),
            )
        },
    ) { padding ->
        if (!loaded) return@Screen Loading()
        val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(
                    name, { name = it }, Modifier.fillMaxWidth().padding(horizontal = Gutter),
                    label = { Text("Nombre") }, singleLine = true, keyboardOptions = words, colors = appFieldColors(),
                )
            }
            item {
                OutlinedTextField(
                    description, { description = it }, Modifier.fillMaxWidth().padding(horizontal = Gutter),
                    label = { Text("Descripción") }, minLines = 3, keyboardOptions = words, colors = appFieldColors(),
                )
            }
            item { SectionTitle("Objetivo") }
            item { ChipRow(ProgramGoal.entries, { it == goal }, { it.label }, { goal = it }) }
        }
    }
}
