package dev.appgym.ui.library

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/** Menú de una sola elección. [none] añade una primera opción que devuelve null. */
@Composable
internal fun <T> OptionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    options: List<T>,
    label: (T) -> String,
    onPick: (T?) -> Unit,
    none: String? = null,
) {
    DropdownMenu(expanded, onDismiss) {
        if (none != null) DropdownMenuItem({ Text(none) }, { onDismiss(); onPick(null) })
        options.forEach { option -> DropdownMenuItem({ Text(label(option)) }, { onDismiss(); onPick(option) }) }
    }
}
