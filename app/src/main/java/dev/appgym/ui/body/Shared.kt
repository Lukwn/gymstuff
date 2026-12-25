package dev.appgym.ui.body

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import dev.appgym.domain.Fmt
import dev.appgym.domain.MeasureUnit
import dev.appgym.domain.WeightUnit
import dev.appgym.ui.components.DatePickerSheet
import dev.appgym.ui.components.ListRow

internal fun MeasureUnit.symbol(weight: WeightUnit): String = when (this) {
    MeasureUnit.WEIGHT -> weight.label
    MeasureUnit.LENGTH -> "cm"
    MeasureUnit.PERCENT -> "%"
}

/** Valor guardado (kg, cm, %) → valor en pantalla. */
internal fun MeasureUnit.shown(value: Double, weight: WeightUnit): Double =
    if (this == MeasureUnit.WEIGHT) value * weight.perKg else value

internal fun MeasureUnit.format(value: Double, weight: WeightUnit): String =
    "${Fmt.num(shown(value, weight), 1)} ${symbol(weight)}"

/** Texto de un campo → valor a guardar; null si está vacío o no tiene sentido. */
internal fun MeasureUnit.stored(text: String, weight: WeightUnit): Double? {
    val v = Fmt.parse(text)?.takeIf { it > 0 && (this != MeasureUnit.PERCENT || it <= 100) } ?: return null
    return if (this == MeasureUnit.WEIGHT) Fmt.toKg(v, weight) else v
}

@Composable
internal fun DecimalField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value,
        { new -> if (new.length <= 8 && new.all { it.isDigit() || it == ',' || it == '.' }) onChange(new) },
        modifier.fillMaxWidth(),
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** Fila que muestra una fecha y abre el calendario. */
@Composable
internal fun DateRow(label: String, millis: Long, modifier: Modifier = Modifier, onPick: (Long) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ListRow(
        label,
        modifier,
        detail = Fmt.day(millis),
        leading = { Icon(Icons.Outlined.CalendarMonth, null) },
        onClick = { open = true },
    )
    if (open) DatePickerSheet(millis, { open = false }, allowFuture = false, onPick = onPick)
}
