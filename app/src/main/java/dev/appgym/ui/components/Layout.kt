package dev.appgym.ui.components

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.appgym.domain.Fmt
import dev.appgym.ui.theme.gym
import kotlin.math.roundToInt

/** Margen lateral de contenido. */
val Gutter = 16.dp

private fun Modifier.rule(color: Color, start: Dp, bottom: Boolean) = drawWithContent {
    drawContent()
    val thick = 1.dp.toPx()
    val x = start.toPx()
    drawRect(color, Offset(x, if (bottom) size.height - thick else 0f), Size(size.width - x, thick))
}

/** Filete de 1 dp sobre el borde de arriba, desde [start] hasta el final. */
fun Modifier.ruleTop(color: Color, start: Dp = 0.dp) = rule(color, start, bottom = false)

/** Como [ruleTop], por abajo. */
fun Modifier.ruleBottom(color: Color, start: Dp = 0.dp) = rule(color, start, bottom = true)

/** Filete suelto de borde a borde. */
@Composable
fun Rule(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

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
    val background = MaterialTheme.colorScheme.background
    // Se guarda como la posición de la lista: al volver, las dos siguen donde estaban.
    val sliding = rememberSaveable(saver = Saver({ it.hidden }, ::SlidingHeader)) { SlidingHeader() }
    Scaffold(
        modifier = if (onBack == null) Modifier.nestedScroll(sliding) else Modifier,
        topBar = {
            if (onBack == null) SectionHeader(title, subtitle, sliding, actions)
            else TopAppBar(
                title = {
                    Column {
                        Text(
                            title.uppercase(Fmt.locale), style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 1.05.em),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle != null) Subtitle(subtitle)
                    }
                },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Volver") } },
                actions = actions,
                // Con subtítulo, las dos líneas no caben en 56.
                expandedHeight = if (subtitle == null) 56.dp else 64.dp,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background),
            )
        },
        floatingActionButton = fab,
        bottomBar = { if (bottomBar != null) Box(Modifier.background(background)) { bottomBar() } },
        containerColor = background,
        content = content,
    )
}

/** La cabecera de una sección se va con la lista y solo vuelve al llegar arriba del todo. */
private class SlidingHeader(hidden: Float = 0f) : NestedScrollConnection {
    var height by mutableIntStateOf(0)
    var hidden by mutableFloatStateOf(hidden)

    private fun move(by: Float): Offset {
        val before = hidden
        hidden = (hidden - by).coerceIn(0f, height.toFloat())
        return Offset(0f, before - hidden)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (available.y < 0) move(available.y) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        if (available.y > 0) move(available.y) else Offset.Zero
}

/** Cabecera de las secciones principales: el título a lo ancho, en mayúsculas. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionHeader(title: String, subtitle: String?, sliding: SlidingHeader, actions: @Composable RowScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).windowInsetsPadding(TopAppBarDefaults.windowInsets).clipToBounds()) {
        Row(
            Modifier.fillMaxWidth()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    sliding.height = placeable.height
                    val up = sliding.hidden.roundToInt().coerceAtMost(placeable.height)
                    layout(placeable.width, placeable.height - up) { placeable.place(0, -up) }
                }
                .padding(top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f).padding(horizontal = Gutter)) {
                BigTitle(title, maxHeight = 104.dp, cap = 124.dp, color = MaterialTheme.colorScheme.onBackground)
                if (subtitle != null) Box(Modifier.padding(top = 8.dp)) { Subtitle(subtitle) }
            }
            Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

@Composable
private fun Subtitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Título de sección con acción opcional a la derecha: un enlace ([action]) o lo que se pase en [trailing]. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onAction: () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 32.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text.uppercase(Fmt.locale), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
        if (action != null) Row(
            Modifier.clickable(role = Role.Button, onClick = onAction).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val ink = MaterialTheme.gym.ink
            Text(action, style = MaterialTheme.typography.labelLarge, color = ink)
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp), tint = ink)
        }
        trailing?.invoke()
    }
}

/** Viñeta a sangre. Sin [color] no tiene fondo y la separa un filete arriba. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    color: Color = Color.Transparent,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val rule = MaterialTheme.colorScheme.outlineVariant
    val outer = modifier.fillMaxWidth().then(if (color == Color.Transparent) Modifier.ruleTop(rule) else Modifier)
    val body = @Composable { Column(Modifier.padding(padding), content = content) }
    if (onClick != null) Surface(onClick, outer, shape = RectangleShape, color = color, content = body)
    else Surface(outer, shape = RectangleShape, color = color, content = body)
}

/** Pulsable y, con [onLongClick] (el que da [ContextMenu]), también manteniendo. */
fun Modifier.menuClickable(onLongClick: (() -> Unit)?, onClickLabel: String? = null, role: Role? = null, onClick: () -> Unit) =
    if (onLongClick == null) clickable(onClickLabel = onClickLabel, role = role, onClick = onClick)
    else combinedClickable(
        onClickLabel = onClickLabel, role = role, onLongClickLabel = "Más opciones", onLongClick = onLongClick, onClick = onClick,
    )

/**
 * Fila de lista: insignia, título, detalle y algo al final, con filete abajo salvo que [rule] sea false.
 * Con [menu] se abre al mantenerla pulsada.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    menu: (() -> List<MenuItem>)? = null,
    rule: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val row = @Composable { rowModifier: Modifier, onLongClick: (() -> Unit)? ->
        Row(
            rowModifier.fillMaxWidth()
                .then(if (onClick == null) Modifier else Modifier.menuClickable(onLongClick, onClick = onClick))
                .then(if (rule) Modifier.ruleBottom(line, Gutter) else Modifier)
                .heightIn(min = 60.dp).padding(horizontal = Gutter, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    if (menu == null) row(modifier, null) else ContextMenu(menu, modifier) { row(Modifier, it) }
}

/** Fila de índice: un destino con titular grande y flecha. */
@Composable
fun IndexRow(title: String, detail: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .ruleTop(MaterialTheme.colorScheme.outlineVariant)
            .heightIn(min = 64.dp).padding(horizontal = Gutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (!detail.isNullOrBlank()) Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null)
    }
}

/** Cifra grande con su etiqueta debajo. */
@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        OneLine(value, MaterialTheme.typography.headlineLarge, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Cifra protagonista en una línea: encoge hasta caber con su unidad y ocupa siempre lo mismo de alto. */
@Composable
fun BigFigure(value: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.displaySmall
    val height = with(LocalDensity.current) { style.lineHeight.toDp() }
    Box(modifier.heightIn(min = height), Alignment.BottomStart) {
        Text(
            value, style = style, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = style.fontSize),
        )
    }
}

/** Pantalla o sección vacía: qué falta y qué hacer. [icon] no se dibuja; se mantiene por quienes lo pasan. */
@Composable
fun EmptyState(
    @Suppress("UNUSED_PARAMETER") icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant).padding(20.dp),
    ) {
        Text(title.uppercase(Fmt.locale), style = MaterialTheme.typography.headlineLarge)
        Text(
            text,
            Modifier.padding(top = 8.dp).widthIn(max = 320.dp),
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
    enabled: Boolean = true,
    small: Boolean = false,
) {
    val gym = MaterialTheme.gym
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = if (small) 48.dp else 60.dp),
        enabled = enabled,
        shape = RectangleShape,
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = gym.ink,
            contentColor = gym.onInk,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
        }
        ButtonLabel(text, small)
    }
}

/** El texto de los botones grandes, en mayúsculas y encogido si hace falta para no partirse. */
@Composable
private fun ButtonLabel(text: String, small: Boolean) {
    val type = MaterialTheme.typography
    val style = if (small) type.headlineSmall.copy(fontSize = 24.sp) else type.headlineLarge.copy(fontSize = 36.sp)
    OneLine(text.uppercase(Fmt.locale), style.copy(lineHeight = 1.em), min = 16)
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
}

/** La tinta actúa y marca lo elegido también en los controles de Material, que por defecto usan el acento. */
@Composable
internal fun InkAccent(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val gym = MaterialTheme.gym
    MaterialTheme(
        colorScheme = scheme.copy(
            primary = gym.ink,
            onPrimary = gym.onInk,
            primaryContainer = scheme.surfaceContainerHigh,
            onPrimaryContainer = scheme.onSurface,
        ),
        content = content,
    )
}

/** Diálogo como viñeta: fondo de página y filete de tinta. */
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    title: String?,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    InkAccent {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface),
            shape = RectangleShape,
            containerColor = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp,
            title = title?.let { { Text(it.uppercase(Fmt.locale), style = MaterialTheme.typography.headlineLarge) } },
            text = text,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
        )
    }
}

/** Confirmación para acciones que borran datos. [confirm] nombra la acción: "Eliminar". */
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = { Text(text) },
        confirmButton = {
            TextButton({ onConfirm(); onDismiss() }) { Text(confirm, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

class MenuItem(val label: String, val icon: ImageVector? = null, val danger: Boolean = false, val onClick: () -> Unit)

/** Menú desplegable en bloque de tinta plana; sus `DropdownMenuItem` salen ya en el color que se lee encima. */
@Composable
fun AppMenu(
    expanded: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, offset: DpOffset = DpOffset.Zero,
    content: @Composable ColumnScope.() -> Unit,
) {
    val gym = MaterialTheme.gym
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            onSurface = gym.onInk, onSurfaceVariant = gym.onInk, error = gym.dangerOnInk,
        ),
    ) {
        DropdownMenu(
            expanded, onDismiss, modifier,
            offset = offset,
            shape = RectangleShape,
            containerColor = gym.ink,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            content = content,
        )
    }
}

/** Botón de tres puntos con su menú. */
@Composable
fun OverflowMenu(items: List<MenuItem>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton({ open = true }) { Icon(Icons.Outlined.MoreVert, "Más opciones") }
        AppMenu(open, { open = false }) { MenuItems(items) { open = false } }
    }
}

@Composable
private fun MenuItems(items: List<MenuItem>, close: () -> Unit) {
    val gym = MaterialTheme.gym
    items.forEach { item ->
        val tint = if (item.danger) gym.dangerOnInk else gym.onInk
        DropdownMenuItem(
            text = { Text(item.label, color = tint) },
            onClick = { close(); item.onClick() },
            leadingIcon = item.icon?.let { { Icon(it, null, tint = tint) } },
        )
    }
}

/**
 * Menú contextual de una fila: [content] recibe lo que hay que hacer al mantenerla pulsada, null sin [menu].
 * [menu] solo se llama con el menú abierto.
 */
@Composable
fun ContextMenu(
    menu: (() -> List<MenuItem>)?,
    modifier: Modifier = Modifier,
    content: @Composable (onLongClick: (() -> Unit)?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        content(if (menu == null) null else ({ open = true }))
        if (menu != null) AppMenu(open, { open = false }, offset = DpOffset(Gutter, 0.dp)) { MenuItems(menu()) { open = false } }
    }
}

/** Etiqueta informativa, no pulsable. */
@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) {
    Box(modifier.border(1.dp, color).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

/** Botón secundario con borde, también para fondos de color. */
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    enabled: Boolean = true,
    small: Boolean = false,
) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = if (small) 48.dp else 60.dp),
        enabled = enabled,
        shape = RectangleShape,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        border = BorderStroke(2.dp, if (enabled) color else color.copy(alpha = 0.3f)),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) { ButtonLabel(text, small) }
}
