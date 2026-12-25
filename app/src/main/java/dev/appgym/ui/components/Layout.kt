package dev.appgym.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.appgym.ui.theme.gym

/** Margen lateral de contenido. */
val Gutter = 16.dp

/** Surco entre viñetas. */
val Seam = 5.dp

/** Espacio que reserva la muesca lateral de navegación en las pantallas principales. */
val LocalRailInset = compositionLocalOf { 0.dp }

/** Armazón común. [content] recibe el relleno que debe aplicar a su lista o columna. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val behavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    val rail = LocalRailInset.current
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            title,
                            style = if (onBack == null) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle != null) Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver") }
                },
                actions = actions,
                scrollBehavior = behavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        },
        floatingActionButton = {
            Box(Modifier.padding(end = rail)) { fab() }
        },
        bottomBar = { if (bottomBar != null) Box(Modifier.background(MaterialTheme.colorScheme.background)) { bottomBar() } },
        containerColor = MaterialTheme.colorScheme.background,
        content = content,
    )
}

/** Título de sección con acción opcional a la derecha. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val rail = LocalRailInset.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = Gutter, end = Gutter + rail),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

/** Viñeta a sangre: llega de borde a borde y reserva espacio interior si hay barra lateral. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val dir = LocalLayoutDirection.current
    val rail = LocalRailInset.current
    val padRight = padding.calculateEndPadding(dir)
    val effective = if (rail > 0.dp && padRight > 0.dp) {
        PaddingValues(
            start = padding.calculateStartPadding(dir),
            top = padding.calculateTopPadding(),
            end = padRight + rail,
            bottom = padding.calculateBottomPadding(),
        )
    } else padding
    val shape = MaterialTheme.shapes.large
    val outer = modifier.fillMaxWidth()
    val body = @Composable { Column(Modifier.padding(effective), content = content) }
    if (onClick != null) Surface(onClick, outer, shape = shape, color = color, content = body)
    else Surface(outer, shape = shape, color = color, content = body)
}

/** Fila de lista: icono o insignia, título, detalle y algo al final. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val rail = LocalRailInset.current
    val click = when {
        onClick == null -> Modifier
        onLongClick == null -> Modifier.clickable(onClick = onClick)
        else -> Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick)
    }
    Row(
        modifier.fillMaxWidth().then(click).heightIn(min = 60.dp)
            .padding(start = Gutter, end = Gutter + rail, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke(this)
    }
}

/** Cifra grande con su etiqueta debajo. */
@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Pantalla o sección vacía: qué falta y qué hacer. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Panel(modifier.padding(vertical = 8.dp), padding = PaddingValues(20.dp)) {
        Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(
            text,
            Modifier.padding(top = 4.dp).widthIn(max = 320.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            InkButton(action, onAction)
        }
    }
}

/** Botón principal de tinta (blanco en oscuro, negro en claro), recto y de alto contraste. */
@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    shape: Shape = MaterialTheme.shapes.small,
) {
    val gym = MaterialTheme.gym
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = gym.ink, contentColor = gym.onInk),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
        }
        Text(text, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
}

/** Confirmación para acciones que borran datos. [confirm] nombra la acción: "Eliminar". */
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.medium,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(text) },
        confirmButton = {
            TextButton({ onConfirm(); onDismiss() }) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

class MenuItem(val label: String, val icon: ImageVector? = null, val danger: Boolean = false, val onClick: () -> Unit)

/** Botón de tres puntos con su menú. */
@Composable
fun OverflowMenu(items: List<MenuItem>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton({ open = true }) { Icon(Icons.Outlined.MoreVert, "Más opciones") }
        DropdownMenu(open, { open = false }) {
            items.forEach { item ->
                val tint = if (item.danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                DropdownMenuItem(
                    text = { Text(item.label, color = tint) },
                    onClick = { open = false; item.onClick() },
                    leadingIcon = item.icon?.let { { Icon(it, null, tint = tint) } },
                )
            }
        }
    }
}

/** Pastilla informativa, no pulsable. */
@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) {
    Surface(modifier.clip(MaterialTheme.shapes.extraSmall), color = color.copy(alpha = 0.16f), contentColor = color) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Botón secundario con borde para fondos de color, donde el `OutlinedButton` de Material casi no se lee. */
@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
    ) { Text(text) }
}
