@file:Suppress("DEPRECATION") // BasicTextField por valor: aquí basta y es más simple que TextFieldState

package dev.appgym.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Fmt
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
            FilledTonalIconButton(
                { onChange(((value ?: 0.0) - step).coerceAtLeast(0.0)) },
                Modifier.size(48.dp),
            ) { Icon(Icons.Outlined.Remove, "Menos $label") }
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
            FilledTonalIconButton({ onChange((value ?: 0.0) + step) }, Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Add, "Más $label")
            }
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
    val rail = LocalRailInset.current
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = Gutter, end = Gutter + rail),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { FilterChip(isSelected(it), { onClick(it) }, { Text(label(it)) }, shape = MaterialTheme.shapes.small) }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    ListRow(title, detail = detail, trailing = { Switch(checked, onChange) }, onClick = { onChange(!checked) })
}

/** Descansos habituales; null = [defaultLabel]. */
@Composable
fun RestPickerDialog(title: String, value: Int?, defaultLabel: String?, onDismiss: () -> Unit, onPick: (Int?) -> Unit) {
    var custom by remember { mutableStateOf(value ?: 90) }
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = MaterialTheme.shapes.medium,
            title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    FilledTonalIconButton({ custom = (custom - 15).coerceAtLeast(0) }, Modifier.size(48.dp)) { Icon(Icons.Outlined.Remove, "Menos") }
                    Text(Fmt.clock(custom.toLong()), style = MaterialTheme.typography.displaySmall)
                    FilledTonalIconButton({ custom = (custom + 15).coerceAtMost(3600) }, Modifier.size(48.dp)) { Icon(Icons.Outlined.Add, "Más") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60, 90, 120, 180, 240, 300).forEach { s ->
                        FilterChip(custom == s, { custom = s }, { Text(Fmt.clock(s.toLong())) })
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
    DatePickerDialog(
        onDismissRequest = onDismiss,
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
    ) { DatePicker(state) }
}

/** Devuelve el mismo día con la hora cambiada. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerSheet(millis: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val current = Instant.ofEpochMilli(millis).atZone(zone)
    val state = rememberTimePickerState(current.hour, current.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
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

/** Campo de texto suave para notas dentro de un [Panel]. */
@Composable
fun NoteField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(14.dp)
            .semantics { contentDescription = placeholder },
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                inner()
            }
        },
    )
}
