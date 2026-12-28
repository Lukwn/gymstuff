@file:Suppress("DEPRECATION") // BasicTextField por valor: aquí basta y es más simple que TextFieldState

package dev.appgym.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Fmt
import dev.appgym.ui.theme.gym
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Cifra editable con − y +. Al tocar la cifra se selecciona entera para escribir encima.
 * [value] null = sin definir; los botones parten de 0.
 * Con [suffix], la unidad va junto a la cifra y no se pinta la etiqueta: ocupa una sola fila.
 */
@Composable
fun NumberStepper(
    label: String,
    value: Double?,
    step: Double,
    onChange: (Double?) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displayMedium,
    suffix: String? = null,
) {
    var field by remember { mutableStateOf(TextFieldValue(value?.let { Fmt.num(it) }.orEmpty())) }
    LaunchedEffect(value) {
        if (Fmt.parse(field.text) != value) field = TextFieldValue(value?.let { Fmt.num(it) }.orEmpty())
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (suffix == null) Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SquareIconButton(Icons.Outlined.Remove, "Menos $label", { onChange(((value ?: 0.0) - step).coerceAtLeast(0.0)) })
            BasicTextField(
                value = field,
                onValueChange = { new ->
                    if (new.text.length <= 7 && new.text.all { it.isDigit() || it == ',' || it == '.' }) {
                        field = new
                        onChange(Fmt.parse(new.text))
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = label }
                    .onFocusChanged { if (it.isFocused) field = field.copy(selection = TextRange(0, field.text.length)) },
                textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                singleLine = true,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { inner ->
                    val number = @Composable { modifier: Modifier ->
                        Box(modifier, contentAlignment = Alignment.Center) {
                            if (field.text.isEmpty()) Text("–", style = style, color = MaterialTheme.colorScheme.outline)
                            inner()
                        }
                    }
                    if (suffix == null) number(Modifier)
                    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        number(Modifier.weight(1f, fill = false).alignByBaseline().width(IntrinsicSize.Min))
                        Text(
                            suffix, Modifier.alignByBaseline().padding(start = 6.dp),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
            SquareIconButton(Icons.Outlined.Add, "Más $label", { onChange((value ?: 0.0) + step) })
        }
    }
}

/** Botón cuadrado con borde: un icono que es el botón. */
@Composable
fun SquareIconButton(icon: ImageVector, description: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).border(1.dp, MaterialTheme.colorScheme.outline).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = MaterialTheme.colorScheme.onSurface) }
}

private val ChipPadding = 12.dp

/** Filtro u opción: elegido es un bloque de tinta; sin elegir, la palabra con un filete. Zona de toque de 48 dp. */
@Composable
fun AppChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier, trailing: ImageVector? = null) {
    val gym = MaterialTheme.gym
    val color = if (selected) gym.onInk else LocalContentColor.current
    val line = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).selectable(selected, role = Role.Checkbox, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.then(if (selected) Modifier.background(gym.ink) else Modifier.border(1.dp, line))
                .heightIn(min = 40.dp).padding(horizontal = ChipPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1)
            if (trailing != null) Icon(trailing, null, Modifier.size(16.dp), tint = color)
        }
    }
}

/** Fila de filtros o de opciones excluyentes con desplazamiento lateral. */
@Composable
fun <T> ChipRow(
    options: List<T>,
    isSelected: (T) -> Boolean,
    label: (T) -> String,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { AppChip(isSelected(it), { onClick(it) }, label(it)) }
    }
}

/** Interruptor recto: encendido, en el acento. */
@Composable
fun AppSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val gym = MaterialTheme.gym
    Box(
        modifier.size(width = 52.dp, height = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(width = 46.dp, height = 26.dp)
                .then(if (checked) Modifier.background(gym.obi) else Modifier.border(2.dp, gym.ink))
                .padding(5.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(16.dp).background(if (checked) gym.onObi else gym.ink))
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    ListRow(title, detail = detail, trailing = { AppSwitch(checked, onChange) }, onClick = { onChange(!checked) })
}

/** Descansos habituales; null = [defaultLabel]. */
@Composable
fun RestPickerDialog(title: String, value: Int?, defaultLabel: String?, onDismiss: () -> Unit, onPick: (Int?) -> Unit) {
    var custom by remember { mutableStateOf(value ?: 90) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    SquareIconButton(Icons.Outlined.Remove, "Menos", { custom = (custom - 15).coerceAtLeast(0) })
                    Text(Fmt.clock(custom.toLong()), style = MaterialTheme.typography.displaySmall)
                    SquareIconButton(Icons.Outlined.Add, "Más", { custom = (custom + 15).coerceAtMost(3600) })
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30, 60, 90, 120, 180, 240, 300).forEach { s ->
                        AppChip(custom == s, { custom = s }, Fmt.clock(s.toLong()))
                    }
                }
            }
        },
        confirmButton = { TextButton({ onPick(custom); onDismiss() }) { Text("Guardar") } },
        dismissButton = {
            if (defaultLabel != null) TextButton({ onPick(null); onDismiss() }) { Text(defaultLabel) }
            else TextButton(onDismiss) { Text("Cancelar") }
        },
    )
}

/** Devuelve el mismo instante con el día cambiado. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerSheet(millis: Long, onDismiss: () -> Unit, allowFuture: Boolean = true, onPick: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val current = Instant.ofEpochMilli(millis).atZone(zone)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = current.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                allowFuture || !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(LocalDate.now())
        },
    )
    InkAccent {
        val colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.background)
        DatePickerDialog(
            onDismissRequest = onDismiss,
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface),
            shape = RectangleShape,
            tonalElevation = 0.dp,
            colors = colors,
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        val date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        onPick(date.atTime(current.toLocalTime()).atZone(zone).toInstant().toEpochMilli())
                    }
                    onDismiss()
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
        ) { DatePicker(state, colors = colors) }
    }
}

/** Devuelve el mismo día con la hora cambiada. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerSheet(millis: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val current = Instant.ofEpochMilli(millis).atZone(zone)
    val state = rememberTimePickerState(current.hour, current.minute, is24Hour = true)
    AppDialog(
        onDismissRequest = onDismiss,
        title = null,
        text = { TimePicker(state) },
        confirmButton = {
            TextButton({
                onPick(current.toLocalDate().atTime(LocalTime.of(state.hour, state.minute)).atZone(zone).toInstant().toEpochMilli())
                onDismiss()
            }) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

/** Colores de `OutlinedTextField`: el foco va en tinta (la forma ya es recta por el tema). */
@Composable
fun appFieldColors(): TextFieldColors {
    val ink = MaterialTheme.gym.ink
    return OutlinedTextFieldDefaults.colors(focusedBorderColor = ink, focusedLabelColor = ink, cursorColor = ink)
}

/** Campo de texto para notas. */
@Composable
fun NoteField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline).padding(14.dp)
            .semantics { contentDescription = placeholder },
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.gym.ink),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                inner()
            }
        },
    )
}
