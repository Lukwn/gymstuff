package dev.appgym.ui.settings

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appgym.app
import dev.appgym.data.repo.AppAccent
import dev.appgym.data.repo.AppSettings
import dev.appgym.data.repo.ThemeMode
import dev.appgym.domain.Fmt
import dev.appgym.domain.Level
import dev.appgym.domain.Physique
import dev.appgym.domain.UserGoal
import dev.appgym.domain.WeightUnit
import dev.appgym.ui.components.AppDialog
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.PlateChips
import dev.appgym.ui.components.RestPickerDialog
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.SwitchRow
import dev.appgym.ui.components.ruleBottom
import dev.appgym.ui.theme.gym
import dev.appgym.ui.theme.swatchColor
import java.time.DayOfWeek
import java.time.format.TextStyle
import kotlinx.coroutines.launch

private enum class RestKind(val label: String, val detail: String? = null) {
    WORK("Entre series"),
    SIDES("Entre lados", "De un brazo o pierna al otro, en ejercicios de un lado cada vez"),
    WARMUP("Tras calentamiento"),
    AFTER("Al cambiar de ejercicio");

    fun read(s: AppSettings) = when (this) {
        WORK -> s.restWorkSec
        SIDES -> s.restSidesSec
        WARMUP -> s.restWarmupSec
        AFTER -> s.restAfterExerciseSec
    }

    fun write(s: AppSettings, seconds: Int) = when (this) {
        WORK -> s.copy(restWorkSec = seconds)
        SIDES -> s.copy(restSidesSec = seconds)
        WARMUP -> s.copy(restWarmupSec = seconds)
        AFTER -> s.copy(restAfterExerciseSec = seconds)
    }
}

@Composable
internal fun SettingsScreen(onBack: () -> Unit) {
    val app = LocalContext.current.app
    val s by app.settings.state.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<RestKind?>(null) }
    fun change(transform: (AppSettings) -> AppSettings) {
        app.scope.launch { app.settings.update(transform) }
    }

    Screen("Ajustes", onBack = onBack) { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                SectionTitle("Apariencia")
                Choice("Tema", ThemeMode.entries, s.theme, { it.label }) { v -> change { it.copy(theme = v) } }
                Choice("Figura", Physique.entries, s.physique ?: Physique.MAN, { it.label }) { v -> change { it.copy(physique = v) } }
                AccentPicker(s.accent) { v -> change { it.copy(accent = v) } }
            }
            item {
                SectionTitle("Unidades y calendario")
                Choice("Peso", WeightUnit.entries, s.weightUnit, { it.label }) { v -> change { it.copy(weightUnit = v) } }
                Choice(
                    "Primer día de la semana",
                    (1..7).toList(),
                    s.firstDayOfWeek,
                    { DayOfWeek.of(it).getDisplayName(TextStyle.FULL, Fmt.locale).replaceFirstChar(Char::uppercase) },
                ) { v -> change { it.copy(firstDayOfWeek = v) } }
            }
            item {
                SectionTitle("Tu semana")
                Choice("Objetivo", UserGoal.entries, s.goal, { it.label }) { v -> change { it.copy(goal = v) } }
                Choice("Días por semana", (1..7).toList(), s.weeklyDays, { "$it" }) { v -> change { it.copy(weeklyDays = v) } }
                Choice("Experiencia", Level.entries, s.level, { it.label }) { v -> change { it.copy(level = v) } }
                SwitchRow("Avisar del resumen semanal", s.weeklyNotice) { v -> change { it.copy(weeklyNotice = v) } }
            }
            item {
                SectionTitle("Entreno")
                SwitchRow("Mantener la pantalla encendida", s.keepScreenOn) { v -> change { it.copy(keepScreenOn = v) } }
                Choice("Paso de peso", listOf(0.5, 1.0, 1.25, 2.5, 5.0, 10.0), s.weightStep, { "${Fmt.num(it)} ${s.weightUnit.label}" }) { v ->
                    change { it.copy(weightStep = v) }
                }
                Choice("Paso de repeticiones", listOf(1.0, 2.0, 5.0), s.repsStep, { Fmt.num(it) }) { v -> change { it.copy(repsStep = v) } }
                Choice("Paso de tiempo", listOf(5, 10, 15, 30, 60), s.timeStepSec, { "$it s" }) { v -> change { it.copy(timeStepSec = v) } }
                Choice("Paso de distancia", listOf(10.0, 50.0, 100.0, 500.0, 1000.0), s.distanceStepM, { Fmt.distance(it) }) { v ->
                    change { it.copy(distanceStepM = v) }
                }
                SwitchRow("Saltar al siguiente ejercicio", s.autoNextExercise, "Al terminar el actual") { v ->
                    change { it.copy(autoNextExercise = v) }
                }
                SwitchRow("Saltar en superserie", s.autoNextInSuperset, "Tras cada serie, pasa al siguiente del grupo") { v ->
                    change { it.copy(autoNextInSuperset = v) }
                }
            }
            item {
                SectionTitle("Discos")
                Column(Modifier.padding(horizontal = Gutter).padding(bottom = 4.dp)) {
                    Text("Discos de tu gimnasio", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Con estos se hacen los dibujos de los ejercicios y la calculadora.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PlateChips(s.weightUnit, s.plates()) { size -> change { it.togglePlate(it.weightUnit, size) } }
            }
            item {
                SectionTitle("Descanso")
                PermissionWarnings()
                SwitchRow("Empezar automáticamente", s.restAuto, "Al guardar una serie") { v -> change { it.copy(restAuto = v) } }
                RestKind.entries.forEach { kind ->
                    ListRow(
                        kind.label,
                        detail = kind.detail,
                        trailing = {
                            Text(
                                Fmt.clock(kind.read(s).toLong()),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                            )
                        },
                        onClick = { editing = kind },
                    )
                }
                SwitchRow("Sonido", s.restSound) { v -> change { it.copy(restSound = v) } }
                SwitchRow("Vibración", s.restVibrate) { v -> change { it.copy(restVibrate = v) } }
            }
            item {
                SectionTitle("Copias")
                SwitchRow("Copia automática", s.autoBackup, "En este móvil, al terminar cada entreno; se guardan las 5 últimas") { v ->
                    change { it.copy(autoBackup = v) }
                }
            }
        }
    }

    editing?.let { kind ->
        RestPickerDialog(kind.label, kind.read(s), defaultLabel = null, onDismiss = { editing = null }) { seconds ->
            if (seconds != null) change { kind.write(it, seconds) }
        }
    }
}

@Composable
private fun AccentPicker(current: AppAccent, onPick: (AppAccent) -> Unit) {
    val options = remember {
        if (Build.VERSION.SDK_INT >= 31) AppAccent.entries else AppAccent.entries.filter { it != AppAccent.DYNAMIC }
    }
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.ruleBottom(colors.outlineVariant, Gutter).padding(horizontal = Gutter, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Color · ${current.label}", style = MaterialTheme.typography.titleMedium)
        Text(
            "Cambia el acento de la app y el icono del lanzador.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        // Muestras contiguas; la elegida, con marco de tinta.
        Column {
            options.chunked(5).forEach { row ->
                Row {
                    row.forEach { accent ->
                        val active = accent == current
                        Box(
                            Modifier
                                .weight(1f).height(52.dp)
                                .background(if (accent == AppAccent.DYNAMIC) colors.surfaceContainerHigh else accent.swatchColor())
                                .then(if (active) Modifier.border(4.dp, MaterialTheme.gym.ink) else Modifier)
                                .clickable(role = Role.RadioButton) { onPick(accent) }
                                .semantics {
                                    contentDescription = accent.label
                                    selected = active
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (accent == AppAccent.DYNAMIC) {
                                Icon(Icons.Outlined.Wallpaper, null, Modifier.size(20.dp), tint = colors.onSurface)
                            }
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Opciones excluyentes: la fila enseña la elegida y las demás se eligen en un diálogo. */
@Composable
private fun <T : Any> Choice(title: String, options: List<T>, value: T?, label: (T) -> String, onPick: (T) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ListRow(
        title,
        trailing = {
            Text(
                value?.let(label) ?: "—",
                Modifier.widthIn(max = 180.dp),
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClick = { open = true },
    )
    if (open) AppDialog(
        onDismissRequest = { open = false },
        title = title,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    val active = option == value
                    ListRow(
                        label(option),
                        Modifier.selectable(active, role = Role.RadioButton) {
                            onPick(option)
                            open = false
                        },
                        trailing = { Mark(active) },
                    )
                }
            }
        },
        confirmButton = { TextButton({ open = false }) { Text("Cancelar") } },
    )
}

/** Marca cuadrada de la opción elegida; el estado lo anuncia la fila. */
@Composable
private fun Mark(selected: Boolean) {
    Box(
        Modifier.size(20.dp).border(1.dp, if (selected) MaterialTheme.gym.ink else MaterialTheme.colorScheme.outline),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(12.dp).background(MaterialTheme.gym.ink))
    }
}

/** Avisa de lo que impide que suene el fin del descanso. Se vuelve a comprobar al regresar de los ajustes. */
@Composable
private fun PermissionWarnings() {
    val context = LocalContext.current
    var notifications by remember { mutableStateOf(true) }
    var exactAlarms by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
        exactAlarms = Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        onPauseOrDispose {}
    }
    if (!notifications) {
        Warning("Las notificaciones están desactivadas, así que no habrá aviso al terminar el descanso.", "Activar notificaciones") {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )
        }
    }
    if (!exactAlarms && Build.VERSION.SDK_INT >= 31) {
        Warning("Sin permiso de alarmas exactas el aviso puede llegar tarde.", "Permitir alarmas exactas") {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))
            )
        }
    }
}

@Composable
private fun Warning(text: String, action: String, onClick: () -> Unit) {
    Panel(Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        TextButton(onClick) { Text(action, color = MaterialTheme.colorScheme.onErrorContainer) }
    }
}
