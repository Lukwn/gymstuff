package dev.appgym.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.appgym.BuildConfig
import dev.appgym.ui.components.Gutter
import dev.appgym.ui.components.ListRow
import dev.appgym.ui.components.Screen
import dev.appgym.ui.components.SectionTitle
import dev.appgym.ui.nav.BackupRoute
import dev.appgym.ui.nav.CalculatorsRoute
import dev.appgym.ui.nav.IntervalTimerRoute
import dev.appgym.ui.nav.SettingsRoute
import dev.appgym.ui.nav.StopwatchRoute
import dev.appgym.ui.nav.UpdateRoute

@Composable
internal fun MoreScreen(nav: NavController) {
    Screen("Más") { padding ->
        LazyColumn(contentPadding = padding) {
            item {
                SectionTitle("Herramientas")
                Entry(Icons.Outlined.Timer, "Cronómetro", "Con vueltas") { nav.navigate(StopwatchRoute) }
                Entry(Icons.Outlined.Timelapse, "Intervalos", "Series de trabajo y descanso") { nav.navigate(IntervalTimerRoute) }
                Entry(Icons.Outlined.Calculate, "Calculadoras", "Para planificar cargas y medidas") { nav.navigate(CalculatorsRoute) }
            }
            item {
                SectionTitle("Datos")
                Entry(Icons.Outlined.SettingsBackupRestore, "Copias e importación", "Guardar, restaurar, exportar e importar") {
                    nav.navigate(BackupRoute)
                }
            }
            item {
                SectionTitle("Ajustes")
                Entry(Icons.Outlined.Settings, "Ajustes", "Apariencia, unidades, entreno y descanso") { nav.navigate(SettingsRoute) }
            }
            item {
                SectionTitle("Acerca de")
                Entry(Icons.Outlined.SystemUpdate, "Actualizar gymstuff", "Versión ${BuildConfig.VERSION_NAME} · Busca una nueva en GitHub") {
                    nav.navigate(UpdateRoute)
                }
                Text(
                    "Datos de ejercicios: free-exercise-db (Unlicense)\n" +
                        "Tipografía Barlow (SIL Open Font License)",
                    Modifier.padding(horizontal = Gutter).padding(bottom = 24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Entry(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    ListRow(
        title,
        detail = detail,
        leading = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = onClick,
    )
}
