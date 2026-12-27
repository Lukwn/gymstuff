package dev.appgym.ui.health

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.appgym.App
import dev.appgym.data.repo.HealthRepo
import dev.appgym.data.repo.HealthStatus
import dev.appgym.data.repo.StepsWeek
import dev.appgym.domain.WeightEntry
import dev.appgym.domain.WeightUnit
import dev.appgym.ui.components.EmptyState
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.InkButton
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Loading
import dev.appgym.ui.components.Panel
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.components.SwitchRow
import dev.appgym.ui.components.appViewModel
import dev.appgym.ui.theme.gym
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val SHOWN = 5

@Composable
internal fun HealthScreen(onBack: () -> Unit) {
    val vm = appViewModel { HealthVm(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        vm.permissionResult(it)
    }

    val saveWeights by vm.saveWeights.collectAsStateWithLifecycle()
    var allWeights by rememberSaveable { mutableStateOf(false) }

    // Los permisos se pueden quitar desde fuera: se vuelve a mirar cada vez que se vuelve.
    LifecycleResumeEffect(vm) {
        vm.load()
        onPauseOrDispose {}
    }

    Screen("Salud", onBack = onBack) { padding ->
        LazyColumn(contentPadding = padding) {
            val granted = vm.granted
            when {
                vm.status == HealthStatus.UNAVAILABLE -> item {
                    EmptyState(Icons.Outlined.MonitorHeart, "No disponible", "Este móvil no admite Health Connect.")
                }
                vm.status == HealthStatus.NEEDS_UPDATE -> item {
                    EmptyState(
                        Icons.Outlined.MonitorHeart,
                        "Falta Health Connect",
                        "Instálalo o actualízalo para ver aquí tus pasos y tu peso.",
                        action = "Instalar o actualizar",
                        onAction = { install(context) },
                    )
                }
                vm.permissionsFailed -> item { Failed("No se pudieron ver los permisos", vm::load) }
                granted == null -> item { Loading(Modifier.padding(32.dp)) }
                else -> {
                    val steps = HealthRepo.STEPS in granted
                    val weight = HealthRepo.WEIGHT in granted
                    if (vm.denied) item {
                        Panel(Modifier.padding(bottom = 8.dp)) {
                            Text("No se ha concedido el permiso. Si no vuelve a salir la pregunta, puedes permitirlo desde Health Connect.")
                        }
                    }
                    if (!steps && !weight) {
                        item {
                            Poster {
                                Column {
                                    Text(
                                        "Tus pasos y tu peso",
                                        style = MaterialTheme.typography.displayLarge,
                                        color = MaterialTheme.gym.onObi,
                                    )
                                    Text(
                                        "Míralos aquí desde Health Connect. gymstuff solo los lee.",
                                        Modifier.padding(top = 8.dp),
                                        color = MaterialTheme.gym.onObi,
                                    )
                                }
                            }
                            InkButton(
                                "Conectar con Health Connect",
                                { launcher.launch(setOf(HealthRepo.STEPS, HealthRepo.WEIGHT)) },
                                Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp),
                            )
                        }
                        if (vm.denied) item { OpenHealthConnect() }
                    } else {
                        if (steps) stepsSection(vm.steps, vm::load)
                        else {
                            item { SectionTitle("Pasos") }
                            item {
                                Missing(Icons.AutoMirrored.Outlined.DirectionsWalk, "Sin permiso para los pasos") {
                                    launcher.launch(setOf(HealthRepo.STEPS))
                                }
                            }
                        }
                        item { SectionTitle("Peso") }
                        if (weight) {
                            weightSection(vm.weights, settings.weightUnit, allWeights, { allWeights = true }, vm::load)
                            item {
                                SwitchRow(
                                    "Guardar en Medidas",
                                    saveWeights,
                                    detail = "Para tus gráficas, tus objetivos y el resumen semanal. Entran también en tus copias.",
                                    onChange = vm::setSaveWeights,
                                )
                            }
                            if (vm.historyAvailable && HealthRepo.HISTORY !in granted) item {
                                ListRow(
                                    "Leer pesos de hace más de 30 días",
                                    leading = { RowIcon(Icons.Outlined.History) },
                                    onClick = { launcher.launch(setOf(HealthRepo.HISTORY)) },
                                )
                            }
                        } else item {
                            Missing(Icons.Outlined.MonitorWeight, "Sin permiso para el peso") {
                                launcher.launch(setOf(HealthRepo.WEIGHT))
                            }
                        }
                        item { OpenHealthConnect() }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.stepsSection(result: Result<StepsWeek>?, retry: () -> Unit) {
    val week = result?.getOrNull()
    if (week != null && week.days.any { it.steps != null }) {
        item { StepsPoster(week) }
        item { WeekChart(week.days) }
        item { StepsStats(week) }
        return
    }
    item { SectionTitle("Pasos") }
    item {
        when {
            result == null -> Loading(Modifier.padding(32.dp))
            week == null -> Failed("No se pudieron leer los pasos", retry)
            else -> EmptyState(
                Icons.AutoMirrored.Outlined.DirectionsWalk,
                "Aún no hay pasos",
                "El móvil empieza a contarlos al dar el permiso y pueden tardar en aparecer. Si los cuenta otra app, comprueba " +
                    "que está en las fuentes de datos de Actividad de Health Connect: solo suman las de esa lista.",
            )
        }
    }
}

private fun LazyListScope.weightSection(
    result: Result<List<WeightEntry>>?,
    unit: WeightUnit,
    all: Boolean,
    showAll: () -> Unit,
    retry: () -> Unit,
) {
    if (result == null) {
        item { Loading(Modifier.padding(32.dp)) }
        return
    }
    val entries = result.getOrNull()
    if (entries == null) {
        item { Failed("No se pudo leer el peso", retry) }
        return
    }
    if (entries.isEmpty()) {
        item {
            EmptyState(
                Icons.Outlined.MonitorWeight,
                "No hay registros de peso",
                "Si usas Google Fit, entra en Perfil → Ajustes y activa «Sincronizar Fit con Health Connect».",
            )
        }
        return
    }
    item { WeightPanel(entries, unit) }
    val several = entries.map { it.origin }.distinct().size > 1
    items(if (all) entries else entries.take(SHOWN), key = { it.id }) { WeightRow(it, unit, several) }
    if (!all && entries.size > SHOWN) item { ShowAll(entries.size, showAll) }
}

@Composable
private fun Failed(title: String, retry: () -> Unit) {
    EmptyState(Icons.Outlined.ErrorOutline, title, "Vuelve a intentarlo en un momento.", action = "Reintentar", onAction = retry)
}

@Composable
private fun Missing(icon: ImageVector, title: String, onGrant: () -> Unit) {
    EmptyState(icon, title, "Concédelo para verlos aquí.", action = "Dar permiso", onAction = onGrant)
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun OpenHealthConnect() {
    val context = LocalContext.current
    ListRow(
        "Abrir Health Connect",
        detail = "Para dar o quitar permisos",
        leading = { RowIcon(Icons.Outlined.Tune) },
        onClick = { open(context, Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) },
    )
}

private fun install(context: Context) = open(
    context,
    Intent(Intent.ACTION_VIEW, "market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding".toUri())
        .setPackage("com.android.vending"),
)

private fun open(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.w("HealthScreen", "No hay quien abra ${intent.action}", e)
    }
}

internal class HealthVm(private val app: App) : ViewModel() {
    val settings = app.settings.state
    val saveWeights = app.health.saveWeights

    var status by mutableStateOf(app.health.status())
        private set
    var granted by mutableStateOf<Set<String>?>(null)
        private set
    var permissionsFailed by mutableStateOf(false)
        private set
    var historyAvailable by mutableStateOf(false)
        private set
    /** La última petición de permiso ha vuelto sin nada concedido. */
    var denied by mutableStateOf(false)
        private set
    /** null = cargando. */
    var steps by mutableStateOf<Result<StepsWeek>?>(null)
        private set
    var weights by mutableStateOf<Result<List<WeightEntry>>?>(null)
        private set

    private var loading: Job? = null

    fun permissionResult(result: Set<String>) {
        denied = result.isEmpty()
        load()
    }

    /** Cancela la lectura anterior para no solaparlas. */
    fun load() {
        loading?.cancel()
        status = app.health.status()
        if (status != HealthStatus.AVAILABLE) return
        permissionsFailed = false
        loading = viewModelScope.launch {
            val permissions = attempt("No se pudieron ver los permisos") {
                historyAvailable = app.health.historyAvailable()
                app.health.granted()
            }.getOrElse {
                permissionsFailed = true
                return@launch
            }
            // Concedido después desde Health Connect: el aviso sobra.
            if (granted?.containsAll(permissions) == false) denied = false
            granted = permissions
            // Lo que ya no tiene permiso se olvida; un fallo anterior se quita para enseñar que se está reintentando.
            if (HealthRepo.STEPS !in permissions || steps?.isFailure == true) steps = null
            if (HealthRepo.WEIGHT !in permissions || weights?.isFailure == true) weights = null
            if (HealthRepo.STEPS in permissions) launch {
                steps = attempt("No se pudieron leer los pasos") { app.health.steps() }
            }
            if (HealthRepo.WEIGHT in permissions) launch {
                weights = attempt("No se pudo leer el peso") { app.health.weights(HealthRepo.HISTORY in permissions) }
                    .onSuccess(::save)
            }
        }
    }

    fun setSaveWeights(on: Boolean) {
        app.health.setSaveWeights(on)
        if (on) weights?.getOrNull()?.let(::save)
    }

    // En el ámbito de la app: salir de la pantalla no corta la escritura.
    private fun save(entries: List<WeightEntry>) {
        app.scope.launch { attempt("No se pudieron guardar los pesos") { app.health.saveNew(entries) } }
    }

    private suspend fun <T> attempt(what: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("HealthVm", what, e)
        Result.failure(e)
    }
}
