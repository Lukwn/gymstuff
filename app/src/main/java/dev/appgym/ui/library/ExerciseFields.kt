@file:Suppress("DEPRECATION") // BasicTextField por valor, como en Inputs.kt

package dev.appgym.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.Seam
import dev.appgym.ui.theme.SlantTopShape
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

/** Campo que se elige en una hoja. [startPadding] deja sitio al corte diagonal de la izquierda. */
@Composable
internal fun FieldCell(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    missing: String? = null,
    maxLines: Int = 1,
    startPadding: Dp = Gutter,
    onClear: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val removable = onClear != null && value != null
    val lacking = missing != null && value == null
    Row(
        modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainerLow)
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 68.dp).padding(start = startPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).align(Alignment.Top).padding(top = 12.dp, bottom = 10.dp, end = if (removable) 0.dp else Gutter)) {
            FieldLabel(label, lacking)
            Text(
                value ?: missing ?: "Sin definir",
                style = if (value != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                color = when {
                    value != null -> colors.onSurface
                    lacking -> colors.error
                    else -> colors.onSurfaceVariant
                },
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClear != null && value != null) IconButton(onClear, Modifier.size(48.dp)) {
            Icon(
                Icons.Outlined.Close,
                "Quitar ${label.removeSuffix(" *").lowercase()}",
                Modifier.size(20.dp),
                tint = colors.onSurfaceVariant,
            )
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
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { inner ->
            Column(Modifier.fillMaxWidth().background(colors.surfaceContainerLow).padding(horizontal = Gutter, vertical = 12.dp)) {
                FieldLabel(label, missing != null)
                Box {
                    if (value.isEmpty()) Text(
                        missing ?: placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (missing != null) colors.error else colors.onSurfaceVariant,
                    )
                    inner()
                }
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
        LazyColumn(
            Modifier.weight(1f, fill = false),
            contentPadding = WindowInsets.navigationBars.asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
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
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
        shape = SlantTopShape(0.07f),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        dragHandle = null,
        // El hueco de la barra de navegación lo pone el contenido, para que la tinta de «Listo» llegue hasta abajo.
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Text(title, Modifier.padding(start = Gutter, end = Gutter, top = 40.dp, bottom = 12.dp), style = MaterialTheme.typography.headlineLarge)
        content { scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onDismiss() } }
    }
}

@Composable
private fun OptionRow(text: String, selected: Boolean, badge: (@Composable () -> Unit)?, modifier: Modifier, check: Boolean = false) {
    val gym = MaterialTheme.gym
    val color = if (selected) gym.onObi else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().background(if (selected) gym.obi else MaterialTheme.colorScheme.surfaceContainerLow)
            .then(modifier).heightIn(min = 56.dp).padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        badge?.invoke()
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = color)
        if (check) Icon(Icons.Outlined.Check, null, tint = color)
    }
}

/** Barra de acción de tinta a sangre, al pie de la pantalla o de una hoja. */
@Composable
internal fun InkBar(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val gym = MaterialTheme.gym
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = Seam)
            .alpha(if (enabled) 1f else 0.4f)
            .background(gym.ink)
            .navigationBarsPadding()
            .height(60.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text, style = MaterialTheme.typography.headlineMedium, color = gym.onInk)
        Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = gym.onInk)
    }
}
