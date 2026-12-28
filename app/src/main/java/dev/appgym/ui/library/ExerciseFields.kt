@file:Suppress("DEPRECATION") // BasicTextField por valor, como en Inputs.kt

package dev.appgym.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Fmt
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.Rule
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.launch

@Composable
internal fun FieldLabel(text: String, missing: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = if (missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Campo que se elige en una hoja: una fila con el valor a la derecha. */
@Composable
internal fun FieldCell(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    onClear: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val removable = onClear != null && value != null
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).ruleBottom(colors.outlineVariant, Gutter)
            .heightIn(min = 60.dp).padding(start = Gutter, end = if (removable) 0.dp else Gutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(
            value ?: "Sin definir",
            Modifier.weight(1f).padding(vertical = 10.dp),
            style = if (value != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
            color = if (value != null) colors.onSurface else colors.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (onClear != null && value != null) IconButton(onClear, Modifier.size(48.dp)) {
            Icon(Icons.Outlined.Close, "Quitar ${label.lowercase()}", Modifier.size(20.dp), tint = colors.onSurfaceVariant)
        }
    }
}

/** Campo de texto que se edita en su sitio; toda la viñeta pone el foco. */
@Composable
internal fun TextCell(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    style: TextStyle,
    singleLine: Boolean = false,
    missing: String? = null,
    minLines: Int = 1,
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = style.copy(color = colors.onSurface),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
        ),
        singleLine = singleLine,
        minLines = minLines,
        cursorBrush = SolidColor(MaterialTheme.gym.ink),
        decorationBox = { inner ->
            Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp)) {
                FieldLabel(label, missing != null)
                Box(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                    if (value.isEmpty()) Text(
                        missing ?: placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (missing != null) colors.error else colors.onSurfaceVariant,
                    )
                    inner()
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(if (missing != null) colors.error else MaterialTheme.gym.ink))
            }
        },
    )
}

/** Hoja de una sola elección: tocar una opción la aplica y cierra. */
@Composable
internal fun <T> ChoiceSheet(
    title: String,
    options: List<T>,
    label: (T) -> String,
    selected: T?,
    onDismiss: () -> Unit,
    badge: (@Composable (T) -> Unit)? = null,
    onPick: (T) -> Unit,
) {
    FieldSheet(title, onDismiss) { close ->
        LazyColumn(Modifier.weight(1f, fill = false), contentPadding = WindowInsets.navigationBars.asPaddingValues()) {
            items(options) { option ->
                val on = option == selected
                OptionRow(
                    label(option), on, badge?.let { { it(option) } },
                    Modifier.selectable(on, role = Role.RadioButton) { onPick(option); close() },
                )
            }
        }
    }
}

/** Hoja de varias elecciones: solo «Listo» guarda. */
@Composable
internal fun <T> MultiChoiceSheet(
    title: String,
    options: List<T>,
    label: (T) -> String,
    selected: Collection<T>,
    onDismiss: () -> Unit,
    badge: (@Composable (T) -> Unit)? = null,
    allowEmpty: Boolean = true,
    onSave: (List<T>) -> Unit,
) {
    var marked by remember { mutableStateOf(selected.toSet()) }
    FieldSheet(title, onDismiss) { close ->
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(options) { option ->
                val on = option in marked
                OptionRow(
                    label(option), on, badge?.let { { it(option) } },
                    Modifier.toggleable(on, role = Role.Checkbox) { marked = if (it) marked + option else marked - option },
                    check = on,
                )
            }
        }
        InkBar("Listo", enabled = allowEmpty || marked.isNotEmpty()) {
            onSave(options.filter { it in marked })
            close()
        }
    }
}

/** [content] recibe la función que cierra la hoja con su animación. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FieldSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.(() -> Unit) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.statusBarsPadding(),
        sheetState = state,
        shape = RectangleShape,
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp,
        dragHandle = null,
        // El hueco de la barra de navegación lo pone el contenido, para que la tinta de «Listo» llegue hasta abajo.
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.onSurface))
        Text(
            title.uppercase(Fmt.locale),
            Modifier.padding(start = Gutter, end = Gutter, top = 24.dp, bottom = 12.dp),
            style = MaterialTheme.typography.headlineLarge,
        )
        Rule()
        content { scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onDismiss() } }
    }
}

@Composable
private fun OptionRow(text: String, selected: Boolean, badge: (@Composable () -> Unit)?, modifier: Modifier, check: Boolean = false) {
    val gym = MaterialTheme.gym
    val colors = MaterialTheme.colorScheme
    // En la elección única lo elegido es un bloque de tinta; en la múltiple basta la marca.
    val inverted = selected && !check
    Row(
        Modifier.fillMaxWidth().background(if (inverted) gym.ink else colors.background)
            .then(modifier).ruleBottom(colors.outlineVariant).heightIn(min = 56.dp).padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        badge?.invoke()
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = if (inverted) gym.onInk else colors.onSurface)
        if (check) SquareMark(selected)
    }
}

/** Casilla y botón de opción: un cuadrado, lleno de tinta al marcarlo. El estado lo anuncia la fila. */
@Composable
internal fun SquareMark(on: Boolean) {
    val gym = MaterialTheme.gym
    Box(
        Modifier.size(22.dp)
            .then(if (on) Modifier.background(gym.ink) else Modifier.border(1.dp, MaterialTheme.colorScheme.outline)),
        Alignment.Center,
    ) {
        if (on) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = gym.onInk)
    }
}

/** La acción de la pantalla o de la hoja, a lo ancho y al pie. */
@Composable
internal fun InkBar(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding().padding(horizontal = Gutter, vertical = 12.dp),
    ) {
        InkButton(text, onClick, Modifier.fillMaxWidth(), enabled = enabled)
    }
}
